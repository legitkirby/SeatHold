package com.seathold.payment.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/** The order fields the payment service needs, read from the order-service internal endpoint. */
public record OrderInfo(
        Long id,
        String orderNo,
        Long userId,
        Long eventId,
        BigDecimal total,
        String status,
        LocalDateTime deadline) {
}
