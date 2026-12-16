package com.seathold.payment.dto;

import java.math.BigDecimal;

public record AmountRequest(BigDecimal amount) {
}