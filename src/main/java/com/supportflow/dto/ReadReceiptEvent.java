package com.supportflow.dto;

import java.time.Instant;

public record ReadReceiptEvent(
        Long conversationId,
        String readerUsername,
        int updatedCount,
        Instant readAt
) {}
