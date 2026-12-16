package com.seathold.order.dto;

import com.seathold.order.entity.Order;
import com.seathold.order.entity.OrderItem;
import com.seathold.order.entity.Ticket;

import java.util.List;

public record OrderDetail(Order order, List<OrderItem> items, UserProfile user,
                          EventDto event, PaymentDto payment, List<Ticket> tickets) {
}