package com.ticketing.order.client;

import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;

import java.util.Map;

@Component
@RequiredArgsConstructor
public class CatalogServiceClient {
    
    private final WebClient.Builder webClientBuilder;
    
    @Value("${services.catalog.url}")
    private String catalogServiceUrl;
    
    public Map<String, Object> getEvent(Long eventId, String token) {
        return webClientBuilder.build()
                .get()
                .uri(catalogServiceUrl + "/api/v1/events/" + eventId)
                .header("Authorization", "Bearer " + token)
                .retrieve()
                .bodyToMono(Map.class)
                .block();
    }
}

