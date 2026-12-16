package com.seathold.order.dto;

import com.seathold.order.entity.Order;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * The minimal order view exchanged with other services over /internal/orders.
 * Never exposes more than the payment service needs to settle a charge.
 */
public record OrderInfo(
        Long id,
        String orderNo,
        Long userId,
        Long eventId,
        BigDecimal total,
        String status,
        LocalDateTime deadline) {

    public static OrderInfo of(Order o) {
        return new OrderInfo(
                o.getId(),
                o.getOrderNo(),
                o.getUserId(),
                o.getEventId(),
                o.getTotal(),
                o.getStatus(),
                o.getDeadline());
    }
}
