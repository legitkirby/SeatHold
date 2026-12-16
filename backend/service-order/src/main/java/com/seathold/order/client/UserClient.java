package com.seathold.order.client;

import com.seathold.common.Result;
import com.seathold.order.dto.UserProfile;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

@FeignClient(name = "service-user", path = "/internal/users")
public interface UserClient {
    @GetMapping("/{id}")
    Result<UserProfile> get(@PathVariable("id") Long id);
}