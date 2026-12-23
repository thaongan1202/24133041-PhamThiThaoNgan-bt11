package com.supportflow.dto;

import jakarta.validation.constraints.NotNull;

public record ReadReceiptRequest(
        @NotNull Long conversationId
) {}
