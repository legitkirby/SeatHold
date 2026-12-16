package com.seathold.payment.provider;

/**
 * A verified provider callback. {@code status} is one of {@code SUCCEEDED} / {@code FAILED} /
 * {@code CANCELLED}; only {@code SUCCEEDED} may ever move money or an order.
 */
public record ProviderOutcome(Long intentId, String providerRef, String status, String message) {
}
