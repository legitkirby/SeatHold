package com.seathold.payment.client;

import com.seathold.common.Result;
import com.seathold.payment.dto.AmountRequest;
import com.seathold.payment.dto.UserProfile;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;

@FeignClient(name = "service-user", path = "/internal/users")
public interface UserClient {

    @PostMapping("/{id}/debit")
    Result<UserProfile> debit(@PathVariable("id") Long id, @RequestBody AmountRequest req);

    @PostMapping("/{id}/credit")
    Result<UserProfile> credit(@PathVariable("id") Long id, @RequestBody AmountRequest req);
}