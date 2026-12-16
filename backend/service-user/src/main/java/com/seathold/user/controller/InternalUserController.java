package com.seathold.user.controller;

import com.seathold.common.Result;
import com.seathold.user.dto.AmountRequest;
import com.seathold.user.dto.UserProfile;
import com.seathold.user.service.UserService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/internal/users")
public class InternalUserController {
    private final UserService userService;

    public InternalUserController(UserService userService) {
        this.userService = userService;
    }

    @GetMapping("/{id}")
    public Result<UserProfile> get(@PathVariable Long id) {
        return Result.ok(userService.profile(id));   // order service checks status == ACTIVE
    }

    @PostMapping("/{id}/debit")
    public Result<UserProfile> debit(@PathVariable Long id, @Valid @RequestBody AmountRequest req) {
        return Result.ok(userService.debit(id, req.amount()));
    }

    @PostMapping("/{id}/credit")
    public Result<UserProfile> credit(@PathVariable Long id, @Valid @RequestBody AmountRequest req) {
        return Result.ok(userService.credit(id, req.amount()));
    }
}