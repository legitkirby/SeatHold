package com.seathold.order.controller;

import com.seathold.common.Result;
import com.seathold.order.dto.MarkPaidRequest;
import com.seathold.order.dto.OrderInfo;
import com.seathold.order.service.OrderService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Service-to-service order API. Reached only through Feign (never the public gateway), so it
 * carries no user identity headers. The payment service uses it to look an order up and to settle
 * it after a charge has definitively succeeded.
 */
@RestController
@RequestMapping("/internal/orders")
public class InternalOrderController {

    private final OrderService orderService;

    public InternalOrderController(OrderService orderService) {
        this.orderService = orderService;
    }

    @GetMapping("/{id}")
    public Result<OrderInfo> get(@PathVariable Long id) {
        return Result.ok(orderService.internalGetInfo(id));
    }

    @PostMapping("/{id}/mark-paid")
    public Result<OrderInfo> markPaid(@PathVariable Long id, @RequestBody MarkPaidRequest req) {
        return Result.ok(orderService.settlePayment(id, req));
    }
}
