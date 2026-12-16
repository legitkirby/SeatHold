package com.seathold.event.dto;

import java.math.BigDecimal;

public record SeatView(Long id, Integer row, Integer col, BigDecimal price, String status) {
}