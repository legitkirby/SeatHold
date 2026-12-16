package com.seathold.payment.provider;

/**
 * The provider's answer to {@link PaymentProvider#createCharge(ChargeRequest)}.
 *
 * <p>{@code status} is one of {@code PROCESSING} (accepted, waiting for the user - the normal case
 * for card / QR methods), {@code SUCCEEDED} (settled synchronously at charge time, e.g. the wallet)
 * or {@code FAILED}.</p>
 */
public record ChargeResult(String providerRef, String status, String token, String payload) {
}
