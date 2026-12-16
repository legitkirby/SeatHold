package com.seathold.order.client;

import com.seathold.common.Result;
import com.seathold.order.dto.HoldSeatsRequest;
import com.seathold.order.dto.SeatDto;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;

import java.util.List;
import java.util.Map;

@FeignClient(name = "service-event", path = "/internal/seats")
public interface EventClient {
    @PostMapping("/hold")
    Result<List<SeatDto>> hold(@RequestBody HoldSeatsRequest req);

    @PostMapping("/release")
    Result<Integer> release(@RequestBody Map<String, String> req);

    @PostMapping("/confirm")
    Result<Integer> confirm(@RequestBody Map<String, Object> req);
}