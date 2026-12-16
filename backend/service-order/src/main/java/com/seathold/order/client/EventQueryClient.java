package com.seathold.order.client;

import com.seathold.common.Result;
import com.seathold.order.dto.EventDto;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

// second client for the same service, so it needs its own contextId
@FeignClient(name = "service-event", contextId = "eventQueryClient", path = "/api/events")
public interface EventQueryClient {
    @GetMapping("/{id}")
    Result<EventDto> get(@PathVariable("id") Long id);
}