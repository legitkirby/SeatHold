package com.seathold.payment.dto;

/** Sent to the order service to mark an order paid once the payment has succeeded. */
public record MarkPaidRequest(String paymentRef, Long paymentId) {
}
