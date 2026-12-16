package com.seathold.order.dto;

import java.math.BigDecimal;

public record SeatDto(Long id, Integer row, Integer col, BigDecimal price, String status) {
}