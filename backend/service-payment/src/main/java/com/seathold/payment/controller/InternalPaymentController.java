package com.seathold.payment.controller;

import com.seathold.common.Result;
import com.seathold.payment.dto.PayRequest;
import com.seathold.payment.dto.RefundRequest;
import com.seathold.payment.entity.Payment;
import com.seathold.payment.service.PaymentService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/internal/payments")
public class InternalPaymentController {
    private final PaymentService paymentService;

    public InternalPaymentController(PaymentService paymentService) {
        this.paymentService = paymentService;
    }

    @PostMapping("/pay")
    public Result<Payment> pay(@Valid @RequestBody PayRequest req) {
        return Result.ok(paymentService.pay(req.orderId(), req.userId(), req.amount()));
    }

    @PostMapping("/refund")
    public Result<Payment> refund(@Valid @RequestBody RefundRequest req) {
        return Result.ok(paymentService.refund(req.orderId()));
    }
    @GetMapping("/by-order/{orderId}")
    public Result<Payment> byOrder(@PathVariable Long orderId) {
        return Result.ok(paymentService.find(orderId));
    }
}