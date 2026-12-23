package com.supportflow.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record CreateConversationRequest(
        @NotBlank(message = "Vui lòng nhập chủ đề cần hỗ trợ.")
        @Size(max = 160, message = "Chủ đề tối đa 160 ký tự.")
        String subject,

        @Size(max = 40, message = "Mã đơn hàng tối đa 40 ký tự.")
        String orderCode,

        @NotBlank(message = "Vui lòng nhập tin nhắn đầu tiên.")
        @Size(max = 2000, message = "Tin nhắn tối đa 2000 ký tự.")
        String initialMessage,

        @Size(max = 80, message = "Mã định danh tin nhắn không hợp lệ.")
        String clientMessageId
) {}
