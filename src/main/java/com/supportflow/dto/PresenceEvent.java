package com.supportflow.dto;

import java.time.Instant;
import java.util.List;

public record PresenceEvent(
        String username,
        String role,
        boolean online,
        int onlineAgentCount,
        List<String> onlineUsernames,
        Instant timestamp
) {}
