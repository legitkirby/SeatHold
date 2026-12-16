package com.seathold.user.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * Registration payload. Email is validated and unique; the password must be 8+ characters with at
 * least one letter and one number, and is hashed with BCrypt before it is ever stored.
 */
public record RegisterRequest(
        @NotBlank
        @Size(min = 3, max = 50)
        @Pattern(regexp = "^[A-Za-z0-9_.-]+$",
                message = "may only contain letters, numbers, dot, dash or underscore")
        String username,

        @NotBlank
        @Email(message = "must be a valid email address")
        @Size(max = 120)
        String email,

        @NotBlank
        @Size(min = 8, max = 100, message = "must be between 8 and 100 characters")
        @Pattern(regexp = "^(?=.*[A-Za-z])(?=.*\\d).+$",
                message = "must contain at least one letter and one number")
        String password) {
}
