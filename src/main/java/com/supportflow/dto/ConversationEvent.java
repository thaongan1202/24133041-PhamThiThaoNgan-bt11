package com.supportflow.dto;

import java.time.Instant;

public record ConversationEvent(
        String eventType, // CREATED, ACCEPTED, CLOSED, UPDATED
        ConversationDto conversation,
        Instant timestamp
) {}
