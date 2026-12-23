package com.supportflow.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record SendMessageRequest(
        @NotNull(message = "Thiếu conversationId.")
        Long conversationId,

        @NotBlank(message = "Nội dung tin nhắn không được để trống.")
        @Size(max = 2000, message = "Nội dung tin nhắn tối đa 2000 ký tự.")
        String content,

        @Size(max = 80, message = "clientMessageId tối đa 80 ký tự.")
        String clientMessageId
) {}
