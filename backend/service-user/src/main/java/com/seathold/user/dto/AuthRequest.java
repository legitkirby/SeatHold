package com.seathold.user.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Sign-in payload. {@code username} accepts either the account username or its email address.
 */
public record AuthRequest(
        @NotBlank @Size(min = 3, max = 120) String username,
        @NotBlank @Size(min = 6, max = 100) String password) {
}