package com.seathold.order.dto;

import java.math.BigDecimal;

public record PayPaymentRequest(Long orderId, Long userId, BigDecimal amount) {
}