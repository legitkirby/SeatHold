package com.seathold.payment.provider;

import java.util.Set;

/**
 * A payment provider (a real PSP such as Stripe / Alipay / WeChat, or the built-in SANDBOX one).
 *
 * <p>The service only ever talks to this interface: it never references a concrete SDK, so a real
 * provider can be dropped in as another Spring bean without touching the surrounding code.</p>
 */
public interface PaymentProvider {

    /** Provider code persisted on the payment (e.g. {@code sandbox}, {@code wallet}, later {@code stripe}). */
    String name();

    /** Payment methods handled by this provider (e.g. {@code card}, {@code alipay}, {@code wallet}). */
    Set<String> methods();

    /**
     * The mode persisted on the intent and shown to the client: {@code SANDBOX} when nothing real is
     * charged, or a real-PSP code such as {@code STRIPE}. Defaults to the sandbox.
     */
    default String mode() {
        return "SANDBOX";
    }

    /** Create the charge at the provider. Called exactly once per intent, right after it is persisted. */
    ChargeResult createCharge(ChargeRequest request);

    /**
     * Verify a provider callback body (signature + payload) and translate it into an outcome.
     *
     * @return the verified outcome, or {@code null} when the (validly signed) event needs no action.
     */
    ProviderOutcome verify(VerifyRequest request);

    /**
     * Ask a live PSP for the authoritative status of a charge, to reconcile when a webhook cannot
     * reach this deployment (e.g. local development). Providers with no pollable charge return
     * {@code null}.
     */
    default ProviderOutcome poll(String providerRef) {
        return null;
    }
}
