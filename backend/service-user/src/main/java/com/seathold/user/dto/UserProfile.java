package com.seathold.user.dto;

import java.math.BigDecimal;

public record UserProfile(Long id, String username, String email, String role, String status, BigDecimal balance) {
}