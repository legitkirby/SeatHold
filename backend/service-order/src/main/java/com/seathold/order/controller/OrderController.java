
package com.seathold.order.controller;

import com.seathold.common.Result;
import com.seathold.order.dto.HoldRequest;
import com.seathold.order.dto.OrderDetail;
import com.seathold.order.entity.Order;
import com.seathold.order.service.OrderService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;

import java.util.List;

import com.alibaba.csp.sentinel.Entry;
import com.alibaba.csp.sentinel.SphU;
import com.alibaba.csp.sentinel.slots.block.BlockException;
import com.seathold.common.BusinessException;
import com.seathold.common.ErrorCode;
import com.seathold.order.config.SentinelConfig;
import org.springframework.jdbc.core.JdbcTemplate;

@RestController
@RequestMapping("/api/orders")
public class OrderController {

    private final OrderService orderService;
    private final JdbcTemplate db;

    public OrderController(OrderService orderService, JdbcTemplate db) {
        this.orderService = orderService;
        this.db = db;
    }

    @PostMapping("/hold")
    public Result<Order> hold(
            @RequestHeader("X-User-Id") Long userId,
            @Valid @RequestBody HoldRequest req) {

        Entry entry;

        try {
            entry = SphU.entry(SentinelConfig.HOLD_RESOURCE);
        } catch (BlockException e) {
            throw new BusinessException(ErrorCode.TOO_MANY_REQUESTS);
        }

        try {
            return Result.ok(
                    orderService.hold(userId, req.eventId(), req.seatIds())
            );
        } finally {
            entry.exit();
        }
    }

    @PostMapping("/{id}/pay")
    public Result<Order> pay(
            @RequestHeader("X-User-Id") Long userId,
            @PathVariable Long id) {

            Order paid=orderService.pay(userId, id);
            db.update("INSERT INTO seathold_user.t_notification(user_id,title,message,type) VALUES(?,?,?,'BOOKING')",userId,"Booking confirmed","Your booking " + paid.getOrderNo() + " is confirmed.");
            return Result.ok(paid);
    }

    @PostMapping("/{id}/cancel")
    public Result<Order> cancel(
            @RequestHeader("X-User-Id") Long userId,
            @PathVariable Long id) {

        return Result.ok(orderService.cancel(userId, id));
    }

    @GetMapping("/{id}")
    public Result<OrderDetail> detail(
            @RequestHeader("X-User-Id") Long userId,
            @PathVariable Long id) {

        return Result.ok(orderService.detail(userId, id));
    }

    @GetMapping
    public Result<List<Order>> list(
            @RequestHeader("X-User-Id") Long userId,
            @RequestParam(required = false) String status) {

        return Result.ok(orderService.list(userId, status));
    }
}
