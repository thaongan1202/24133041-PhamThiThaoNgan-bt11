package com.supportflow.dto;

import jakarta.validation.constraints.NotNull;

public record TypingRequest(
        @NotNull Long conversationId,
        boolean typing
) {}
