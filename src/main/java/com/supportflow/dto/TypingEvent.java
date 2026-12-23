package com.supportflow.dto;

import java.time.Instant;

public record TypingEvent(
        Long conversationId,
        String username,
        String fullName,
        String role,
        boolean typing,
        Instant timestamp
) {}
