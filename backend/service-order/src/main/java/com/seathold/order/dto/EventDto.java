package com.seathold.order.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public record EventDto(Long id, String name, String venue, LocalDateTime startTime,
                       String status, BigDecimal price) {
}