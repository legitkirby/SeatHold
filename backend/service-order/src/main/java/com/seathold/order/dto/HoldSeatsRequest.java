package com.seathold.order.dto;

import java.util.List;

public record HoldSeatsRequest(Long eventId, List<Long> seatIds, String holdRef) {
}