package com.seathold.order.service;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class ExpiryTask {
    private final OrderService orderService;

    public ExpiryTask(OrderService orderService) {
        this.orderService = orderService;
    }

    // 5 seconds after the previous scan finished
    @Scheduled(fixedDelay = 5000)
    public void scan() {
        orderService.expireOverdue();
    }
}