package com.seathold.order.dto;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import java.util.List;

public record HoldRequest(@NotNull Long eventId, @NotEmpty List<Long> seatIds) {
}