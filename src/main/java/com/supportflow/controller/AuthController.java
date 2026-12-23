package com.supportflow.controller;

import com.supportflow.dto.RegisterRequest;
import com.supportflow.dto.UserSummaryDto;
import com.supportflow.security.CustomUserDetails;
import com.supportflow.service.PresenceService;
import com.supportflow.service.UserService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final UserService userService;
    private final PresenceService presenceService;

    public AuthController(UserService userService, PresenceService presenceService) {
        this.userService = userService;
        this.presenceService = presenceService;
    }

    @PostMapping("/register")
    public ResponseEntity<UserSummaryDto> register(@Valid @RequestBody RegisterRequest request) {
        UserSummaryDto created = userService.registerCustomer(request);
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    @GetMapping("/me")
    public ResponseEntity<Map<String, Object>> me(@AuthenticationPrincipal CustomUserDetails user) {
        return ResponseEntity.ok(Map.of(
                "id", user.getId(),
                "username", user.getUsername(),
                "fullName", user.getFullName(),
                "email", user.getEmail(),
                "avatarColor", user.getAvatarColor(),
                "role", user.getPrimaryRole(),
                "onlineAgentCount", presenceService.getOnlineAgentCount()
        ));
    }

    @GetMapping("/presence")
    public ResponseEntity<?> presence(@AuthenticationPrincipal CustomUserDetails user) {
        return ResponseEntity.ok(presenceService.snapshotFor(user.getUsername(), user.getPrimaryRole()));
    }
}
