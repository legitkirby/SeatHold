package com.seathold.payment.dto;

/**
 * What the frontend needs to know before it shows a payment surface: which rail is live and, for a
 * live card rail, the publishable key Stripe Elements must be initialised with. The publishable key
 * is public by design.
 */
public record PaymentConfigView(String mode, String publishableKey, String currency) {
}
