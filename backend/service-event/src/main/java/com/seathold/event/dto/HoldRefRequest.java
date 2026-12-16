package com.seathold.event.dto;

import jakarta.validation.constraints.NotBlank;

public record HoldRefRequest(@NotBlank String holdRef) {
}