package com.seathold.payment.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;

public record PayRequest(
        @NotNull Long orderId,
        @NotNull Long userId,
        @NotNull @DecimalMin("0.01") BigDecimal amount) {
}