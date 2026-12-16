package com.seathold.event.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import java.util.List;

public record HoldSeatsRequest(
        @NotNull Long eventId,
        @NotEmpty List<Long> seatIds,
        @NotBlank String holdRef) {
}