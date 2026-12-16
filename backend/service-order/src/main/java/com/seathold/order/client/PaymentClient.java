package com.seathold.order.client;

import com.seathold.common.Result;
import com.seathold.order.dto.PayPaymentRequest;
import com.seathold.order.dto.PaymentDto;
import com.seathold.order.dto.RefundPaymentRequest;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;

@FeignClient(name = "service-payment", path = "/internal/payments")
public interface PaymentClient {
    @PostMapping("/pay")
    Result<PaymentDto> pay(@RequestBody PayPaymentRequest req);

    @PostMapping("/refund")
    Result<PaymentDto> refund(@RequestBody RefundPaymentRequest req);

    @GetMapping("/by-order/{orderId}")
    Result<PaymentDto> byOrder(@PathVariable("orderId") Long orderId);
}