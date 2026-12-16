package com.seathold.event.controller;

import com.seathold.common.Result;
import com.seathold.event.dto.ConfirmRequest;
import com.seathold.event.dto.HoldRefRequest;
import com.seathold.event.dto.HoldSeatsRequest;
import com.seathold.event.dto.SeatView;
import com.seathold.event.service.EventService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/internal/seats")
public class InternalSeatController {
    private final EventService eventService;

    public InternalSeatController(EventService eventService) {
        this.eventService = eventService;
    }

    @PostMapping("/hold")
    public Result<List<SeatView>> hold(@Valid @RequestBody HoldSeatsRequest req) {
        return Result.ok(eventService.hold(req));
    }

    @PostMapping("/release")
    public Result<Integer> release(@Valid @RequestBody HoldRefRequest req) {
        return Result.ok(eventService.release(req.holdRef()));
    }

    @PostMapping("/confirm")
    public Result<Integer> confirm(@Valid @RequestBody ConfirmRequest req) {
        return Result.ok(eventService.confirm(req.holdRef(), req.expected()));
    }
}