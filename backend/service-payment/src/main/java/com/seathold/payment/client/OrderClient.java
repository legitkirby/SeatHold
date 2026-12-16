package com.seathold.payment.client;

import com.seathold.common.Result;
import com.seathold.payment.dto.MarkPaidRequest;
import com.seathold.payment.dto.OrderInfo;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;

@FeignClient(name = "service-order", path = "/internal/orders")
public interface OrderClient {

    @GetMapping("/{id}")
    Result<OrderInfo> get(@PathVariable("id") Long id);

    @PostMapping("/{id}/mark-paid")
    Result<OrderInfo> markPaid(@PathVariable("id") Long id, @RequestBody MarkPaidRequest req);
}
