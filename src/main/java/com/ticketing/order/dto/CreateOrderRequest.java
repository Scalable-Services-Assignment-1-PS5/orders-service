package com.ticketing.order.dto;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import lombok.Data;
import java.util.List;

@Data
public class CreateOrderRequest {
    @NotNull(message = "Event ID is required")
    private Long eventId;
    
    @NotEmpty(message = "Seat IDs are required")
    private List<Long> seatIds;
}

