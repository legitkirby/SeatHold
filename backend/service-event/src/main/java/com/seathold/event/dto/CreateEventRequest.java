package com.seathold.event.dto;

import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.time.LocalDateTime;

public record CreateEventRequest(
        @NotBlank @Size(max = 100) String name,
        @NotBlank @Size(max = 100) String venue,
        @Size(max = 60) String city,
        @Size(max = 40) String category,
        @Size(max = 1000) String description,
        @Size(max = 300) String imageUrl,
        @NotNull LocalDateTime startTime,
        @NotNull @DecimalMin("0.01") @DecimalMax("100000") @Digits(integer = 6, fraction = 2) BigDecimal price,
        @NotNull @Min(1) @Max(50) Integer rows,
        @NotNull @Min(1) @Max(50) Integer cols) {
}
