package com.seathold.payment.dto;

import jakarta.validation.constraints.NotNull;

public record RefundRequest(@NotNull Long orderId) {
}