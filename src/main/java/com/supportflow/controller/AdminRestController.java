package com.supportflow.controller;

import com.supportflow.dto.CreateAgentRequest;
import com.supportflow.dto.DashboardStatsDto;
import com.supportflow.dto.UserSummaryDto;
import com.supportflow.service.AnalyticsService;
import com.supportflow.service.UserService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/admin")
public class AdminRestController {

    private final AnalyticsService analyticsService;
    private final UserService userService;

    public AdminRestController(AnalyticsService analyticsService, UserService userService) {
        this.analyticsService = analyticsService;
        this.userService = userService;
    }

    @GetMapping("/stats")
    public DashboardStatsDto stats() {
        return analyticsService.getStats();
    }

    @GetMapping("/agents")
    public List<UserSummaryDto> agents() {
        return userService.listAgents();
    }

    @PostMapping("/agents")
    public ResponseEntity<UserSummaryDto> createAgent(@Valid @RequestBody CreateAgentRequest req) {
        return ResponseEntity.status(HttpStatus.CREATED).body(userService.createAgent(req));
    }

    @GetMapping("/customers")
    public List<UserSummaryDto> customers() {
        return userService.listCustomers();
    }

    @PatchMapping("/users/{userId}/active")
    public UserSummaryDto setActive(@PathVariable Long userId,
                                    @RequestBody Map<String, Boolean> body,
                                    @org.springframework.security.core.annotation.AuthenticationPrincipal com.supportflow.security.CustomUserDetails actor) {
        boolean active = Boolean.TRUE.equals(body.get("active"));
        if (!active && actor != null && actor.getId().equals(userId)) {
            throw new com.supportflow.exception.BadRequestException("Không thể tự khóa tài khoản quản trị đang đăng nhập.");
        }
        return userService.toggleUserActive(userId, active);
    }
}
