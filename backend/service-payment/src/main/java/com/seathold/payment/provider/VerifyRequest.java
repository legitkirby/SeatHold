package com.seathold.payment.provider;

/** A raw callback: the exact body bytes plus the signature header, untouched by the framework. */
public record VerifyRequest(String rawBody, String signature) {
}
