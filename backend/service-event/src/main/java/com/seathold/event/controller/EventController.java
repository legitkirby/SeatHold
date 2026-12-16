
package com.seathold.event.controller;

import com.seathold.common.BusinessException;
import com.seathold.common.ErrorCode;
import com.seathold.common.Result;
import com.seathold.event.dto.CreateEventRequest;
import com.seathold.event.dto.PageResult;
import com.seathold.event.dto.SeatView;
import com.seathold.event.entity.Event;
import com.seathold.event.service.EventService;

import jakarta.validation.Valid;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/events")
public class EventController {

    private final EventService eventService;

    public EventController(EventService eventService) {
        this.eventService = eventService;
    }

    @PostMapping
    public Result<Event> create(
            @RequestHeader("X-User-Role") String role,
            @Valid @RequestBody CreateEventRequest req) {

        if (!"ADMIN".equals(role)) {
            throw new BusinessException(ErrorCode.FORBIDDEN, "Administrator only");
        }

        return Result.ok(eventService.create(req));
    }

    @GetMapping
    public Result<PageResult<Event>> list(
            @RequestParam(defaultValue = "1") long page,
            @RequestParam(defaultValue = "10") long size,
            @RequestParam(required = false) String category,
            @RequestParam(required = false) String city,
            @RequestParam(required = false) String q,
            @RequestParam(required = false) String sort) {

        return Result.ok(eventService.list(page, size, category, city, q, sort));
    }

    @GetMapping("/{id}")
    public Result<Event> get(@PathVariable Long id) {
        return Result.ok(eventService.get(id));
    }

    @GetMapping("/{id}/seats")
    public Result<List<SeatView>> seats(@PathVariable Long id) {
        return Result.ok(eventService.seatMap(id));
    }

    @Value("${server.port}")
    private String port;

    @GetMapping("/instance-info")
    public Result<Map<String, String>> instanceInfo() {
        return Result.ok(Map.of("port", port));
    }
}
