package com.seathold.payment.dto;

import java.math.BigDecimal;

public record UserProfile(Long id, String username, String role, String status, BigDecimal balance) {
}