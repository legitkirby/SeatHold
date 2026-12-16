package com.seathold.event.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;

public record ConfirmRequest(@NotBlank String holdRef, @Min(1) int expected) {
}