package com.seathold.payment.dto;

import jakarta.validation.constraints.NotBlank;

/** SANDBOX-only: the simulated provider outcome ({@code success} | {@code fail} | {@code cancel}). */
public record SimulateRequest(@NotBlank String outcome) {
}
