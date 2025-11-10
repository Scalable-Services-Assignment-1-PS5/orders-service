package com.ticketing.order.client;

import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;

import java.math.BigDecimal;
import java.util.Map;

@Component
@RequiredArgsConstructor
public class PaymentServiceClient {
    
    private final WebClient.Builder webClientBuilder;
    
    @Value("${services.payment.url}")
    private String paymentServiceUrl;
    
    public Map<String, Object> chargePayment(String orderId, BigDecimal amount, String idempotencyKey, String token) {
        Map<String, Object> request = Map.of(
            "orderId", orderId,
            "amount", amount
        );
        
        return webClientBuilder.build()
                .post()
                .uri(paymentServiceUrl + "/api/v1/payments/charge")
                .header("Authorization", "Bearer " + token)
                .header("Idempotency-Key", idempotencyKey)
                .bodyValue(request)
                .retrieve()
                .bodyToMono(Map.class)
                .block();
    }
}

