package com.ticketing.order.client;

import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;

import java.util.List;
import java.util.Map;

@Component
@RequiredArgsConstructor
public class SeatingServiceClient {
    
    private final WebClient.Builder webClientBuilder;
    
    @Value("${services.seating.url}")
    private String seatingServiceUrl;
    
    @SuppressWarnings("unchecked")
    public List<Map<String, Object>> getSeats(Long eventId, String token) {
        return (List<Map<String, Object>>) (List<?>) webClientBuilder.build()
                .get()
                .uri(seatingServiceUrl + "/api/v1/seats?eventId=" + eventId)
                .header("Authorization", "Bearer " + token)
                .retrieve()
                .bodyToFlux(Map.class)
                .collectList()
                .block();
    }
    
    public Map<String, Object> reserveSeats(String orderId, List<Long> seatIds, String token) {
        Map<String, Object> request = Map.of(
            "orderId", orderId,
            "seatIds", seatIds
        );
        
        return webClientBuilder.build()
                .post()
                .uri(seatingServiceUrl + "/api/v1/seats/reserve")
                .header("Authorization", "Bearer " + token)
                .bodyValue(request)
                .retrieve()
                .bodyToMono(Map.class)
                .block();
    }
    
    public void allocateSeats(String orderId, String token) {
        webClientBuilder.build()
                .post()
                .uri(seatingServiceUrl + "/api/v1/seats/allocate")
                .header("Authorization", "Bearer " + token)
                .bodyValue(Map.of("orderId", orderId))
                .retrieve()
                .bodyToMono(Void.class)
                .block();
    }
    
    public void releaseSeats(String orderId, String token) {
        webClientBuilder.build()
                .post()
                .uri(seatingServiceUrl + "/api/v1/seats/release")
                .header("Authorization", "Bearer " + token)
                .bodyValue(Map.of("orderId", orderId))
                .retrieve()
                .bodyToMono(Void.class)
                .block();
    }
}

