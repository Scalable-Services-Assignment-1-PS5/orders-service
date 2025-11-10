package com.ticketing.order.service;

import com.ticketing.order.client.CatalogServiceClient;
import com.ticketing.order.client.PaymentServiceClient;
import com.ticketing.order.client.SeatingServiceClient;
import com.ticketing.order.dto.CreateOrderRequest;
import com.ticketing.order.dto.OrderResponse;
import com.ticketing.order.dto.TicketResponse;
import com.ticketing.order.entity.Order;
import com.ticketing.order.entity.OrderStatus;
import com.ticketing.order.entity.Ticket;
import com.ticketing.order.exception.BadRequestException;
import com.ticketing.order.exception.NotFoundException;
import com.ticketing.order.repository.OrderRepository;
import com.ticketing.order.repository.TicketRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
public class OrderService {
    
    private final OrderRepository orderRepository;
    private final TicketRepository ticketRepository;
    private final CatalogServiceClient catalogClient;
    private final SeatingServiceClient seatingClient;
    private final PaymentServiceClient paymentClient;
    
    private static final BigDecimal TAX_RATE = new BigDecimal("0.05"); // 5% tax
    
    @Transactional
    public OrderResponse createOrder(CreateOrderRequest request, String idempotencyKey, Long userId, String token) {
        // Check idempotency
        Order existingOrder = orderRepository.findByIdempotencyKey(idempotencyKey).orElse(null);
        if (existingOrder != null) {
            log.info("Idempotent request detected, returning existing order");
            return mapToResponse(existingOrder);
        }
        
        String orderId = "ORD-" + UUID.randomUUID().toString();
        
        // Step 1: Validate event exists and is ON_SALE
        Map<String, Object> event = catalogClient.getEvent(request.getEventId(), token);
        if (event == null || !"ON_SALE".equals(event.get("status"))) {
            throw new BadRequestException("Event is not available for purchase");
        }
        
        // Step 2: Reserve seats
        log.info("Reserving seats for order: {}", orderId);
        Map<String, Object> reservation;
        try {
            reservation = seatingClient.reserveSeats(orderId, request.getSeatIds(), token);
        } catch (Exception e) {
            log.error("Failed to reserve seats: {}", e.getMessage());
            throw new BadRequestException("Failed to reserve seats: " + e.getMessage());
        }
        
        // Step 3: Get seat details and calculate total
        List<Map<String, Object>> seats = seatingClient.getSeats(request.getEventId(), token);
        BigDecimal subtotal = request.getSeatIds().stream()
                .map(seatId -> seats.stream()
                        .filter(s -> ((Number) s.get("id")).longValue() == seatId)
                        .findFirst()
                        .map(s -> new BigDecimal(s.get("price").toString()))
                        .orElse(BigDecimal.ZERO))
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        
        BigDecimal tax = subtotal.multiply(TAX_RATE).setScale(2, RoundingMode.HALF_UP);
        BigDecimal total = subtotal.add(tax);
        
        // Step 4: Create order record
        Order order = new Order();
        order.setOrderId(orderId);
        order.setIdempotencyKey(idempotencyKey);
        order.setUserId(userId);
        order.setEventId(request.getEventId());
        order.setSubtotal(subtotal);
        order.setTax(tax);
        order.setTotal(total);
        order.setStatus(OrderStatus.PENDING);
        order = orderRepository.save(order);
        
        // Step 5: Process payment
        log.info("Processing payment for order: {}", orderId);
        Map<String, Object> payment;
        try {
            payment = paymentClient.chargePayment(orderId, total, idempotencyKey, token);
        } catch (Exception e) {
            log.error("Payment failed: {}", e.getMessage());
            // Compensating transaction: release seats
            try {
                seatingClient.releaseSeats(orderId, token);
            } catch (Exception ex) {
                log.error("Failed to release seats during rollback: {}", ex.getMessage());
            }
            order.setStatus(OrderStatus.FAILED);
            orderRepository.save(order);
            throw new BadRequestException("Payment failed: " + e.getMessage());
        }
        
        // Step 6: Check payment status
        String paymentStatus = (String) payment.get("status");
        if (!"SUCCESS".equals(paymentStatus)) {
            log.warn("Payment not successful: {}", paymentStatus);
            // Release seats
            try {
                seatingClient.releaseSeats(orderId, token);
            } catch (Exception ex) {
                log.error("Failed to release seats: {}", ex.getMessage());
            }
            order.setStatus(OrderStatus.FAILED);
            orderRepository.save(order);
            throw new BadRequestException("Payment failed: " + payment.get("failureReason"));
        }
        
        // Step 7: Allocate seats (finalize reservation)
        log.info("Allocating seats for order: {}", orderId);
        try {
            seatingClient.allocateSeats(orderId, token);
        } catch (Exception e) {
            log.error("Failed to allocate seats: {}", e.getMessage());
            // Payment succeeded but allocation failed - this is a critical error
            order.setStatus(OrderStatus.FAILED);
            orderRepository.save(order);
            throw new BadRequestException("Failed to finalize seat allocation");
        }
        
        // Step 8: Generate tickets
        log.info("Generating tickets for order: {}", orderId);
        for (Long seatId : request.getSeatIds()) {
            Map<String, Object> seat = seats.stream()
                    .filter(s -> ((Number) s.get("id")).longValue() == seatId)
                    .findFirst()
                    .orElseThrow(() -> new NotFoundException("Seat not found"));
            
            Ticket ticket = new Ticket();
            ticket.setTicketNumber("TKT-" + UUID.randomUUID().toString());
            ticket.setOrderId(orderId);
            ticket.setEventId(request.getEventId());
            ticket.setSeatId(seatId);
            ticket.setSeatNumber((String) seat.get("seatNumber"));
            ticket.setPrice(new BigDecimal(seat.get("price").toString()));
            ticketRepository.save(ticket);
        }
        
        // Step 9: Confirm order
        order.setStatus(OrderStatus.CONFIRMED);
        order = orderRepository.save(order);
        
        log.info("Order completed successfully: {}", orderId);
        return mapToResponse(order);
    }
    
    public OrderResponse getOrderById(Long id) {
        Order order = orderRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Order not found"));
        return mapToResponse(order);
    }
    
    public OrderResponse getOrderByOrderId(String orderId) {
        Order order = orderRepository.findByOrderId(orderId)
                .orElseThrow(() -> new NotFoundException("Order not found"));
        return mapToResponse(order);
    }
    
    @Transactional
    public OrderResponse cancelOrder(Long id, String token) {
        Order order = orderRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Order not found"));
        
        if (order.getStatus() != OrderStatus.CONFIRMED) {
            throw new BadRequestException("Only confirmed orders can be cancelled");
        }
        
        // Release seats
        try {
            seatingClient.releaseSeats(order.getOrderId(), token);
        } catch (Exception e) {
            log.error("Failed to release seats during cancellation: {}", e.getMessage());
        }
        
        order.setStatus(OrderStatus.CANCELLED);
        order = orderRepository.save(order);
        
        return mapToResponse(order);
    }
    
    private OrderResponse mapToResponse(Order order) {
        List<Ticket> tickets = ticketRepository.findByOrderId(order.getOrderId());
        List<TicketResponse> ticketResponses = tickets.stream()
                .map(t -> new TicketResponse(
                    t.getId(),
                    t.getTicketNumber(),
                    t.getEventId(),
                    t.getSeatId(),
                    t.getSeatNumber(),
                    t.getPrice()
                ))
                .collect(Collectors.toList());
        
        return new OrderResponse(
            order.getId(),
            order.getOrderId(),
            order.getEventId(),
            order.getSubtotal(),
            order.getTax(),
            order.getTotal(),
            order.getStatus().name(),
            order.getCreatedAt(),
            ticketResponses
        );
    }
}

