package com.seathold.payment.dto;

import jakarta.validation.constraints.NotBlank;

import java.math.BigDecimal;

/**
 * Create-intent request.
 *
 * <p>For {@code purpose=ORDER} the amount is ignored and derived server-side from the order;
 * {@code orderId} is required. For {@code purpose=TOPUP} the amount is required and must be
 * positive and within the configured maximum; {@code orderId} is ignored.</p>
 */
public record CreateIntentRequest(
        @NotBlank String purpose,
        Long orderId,
        BigDecimal amount,
        @NotBlank String method) {
}
