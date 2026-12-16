package com.seathold.payment.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * The public shape of a payment intent. {@code mode} is {@code SANDBOX} for the simulated methods
 * and {@code STRIPE} for card payments confirmed through Stripe Elements, in which case
 * {@code clientSecret} is present and {@code qrPayload} is not.
 */
public record PaymentIntentView(
        Long id,
        String purpose,
        String method,
        BigDecimal amount,
        String currency,
        String status,
        String mode,
        String providerRef,
        String clientSecret,
        String qrPayload,
        LocalDateTime expiresAt,
        LocalDateTime createdAt) {
}
