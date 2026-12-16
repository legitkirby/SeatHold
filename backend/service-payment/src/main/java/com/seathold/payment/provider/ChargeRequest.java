package com.seathold.payment.provider;

import java.math.BigDecimal;

/** Everything a provider needs to open a charge. Never contains card/bank credentials. */
public record ChargeRequest(Long intentId, Long orderId, Long userId,
                            BigDecimal amount, String currency,
                            String purpose, String method) {
}
