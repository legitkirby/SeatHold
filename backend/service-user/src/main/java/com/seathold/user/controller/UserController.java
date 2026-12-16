package com.seathold.user.controller;

import com.seathold.common.Result;
import com.seathold.user.dto.AuthRequest;
import com.seathold.user.dto.LoginResponse;
import com.seathold.user.dto.RegisterRequest;
import com.seathold.user.entity.User;
import com.seathold.user.service.UserService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;
import com.seathold.user.dto.UserProfile;
import com.seathold.user.dto.AmountRequest;



import java.util.Map;

@RestController
@RequestMapping("/api/users")
public class UserController {
    private final UserService userService;

    public UserController(UserService userService) {
        this.userService = userService;
    }

    @PostMapping("/register")
    public Result<Map<String, Object>> register(@Valid @RequestBody RegisterRequest req) {
        User u = userService.register(req.username(), req.email(), req.password());
        return Result.ok(Map.of("userId", u.getId(), "username", u.getUsername(), "email", u.getEmail()));
    }

    @PostMapping("/login")
    public Result<LoginResponse> login(@Valid @RequestBody AuthRequest req) {
        return Result.ok(userService.login(req.username(), req.password()));
    }
    @GetMapping("/me")
    public Result<UserProfile> me(@RequestHeader("X-User-Id") Long userId) {
        return Result.ok(userService.profile(userId));
    }

    @PostMapping("/me/topup")
    public Result<UserProfile> topup(@RequestHeader("X-User-Id") Long userId,
                                     @Valid @RequestBody AmountRequest req) {
        return Result.ok(userService.topup(userId, req.amount()));
    }
}