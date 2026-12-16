package com.seathold.order.dto;

/**
 * Sent by the payment service once a charge has definitively succeeded.
 * Carries the provider reference and the payment id for traceability only.
 */
public record MarkPaidRequest(String paymentRef, Long paymentId) {
}
