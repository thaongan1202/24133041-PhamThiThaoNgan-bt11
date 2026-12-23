package com.supportflow.websocket;

import com.supportflow.dto.ReadReceiptRequest;
import com.supportflow.dto.SendMessageRequest;
import com.supportflow.dto.TypingRequest;
import com.supportflow.exception.BadRequestException;
import com.supportflow.exception.ForbiddenOperationException;
import com.supportflow.exception.ResourceNotFoundException;
import com.supportflow.service.MessageService;
import com.supportflow.service.RealtimeNotificationService;
import jakarta.validation.Valid;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.messaging.handler.annotation.MessageExceptionHandler;
import org.springframework.messaging.handler.annotation.MessageMapping;
import org.springframework.messaging.handler.annotation.Payload;
import org.springframework.stereotype.Controller;
import org.springframework.validation.annotation.Validated;

import java.security.Principal;

@Controller
@Validated
public class ChatWebSocketController {

    private static final Logger log = LoggerFactory.getLogger(ChatWebSocketController.class);

    private final MessageService messageService;
    private final RealtimeNotificationService notificationService;
    private final WebSocketRateLimiter rateLimiter;

    public ChatWebSocketController(MessageService messageService,
                                   RealtimeNotificationService notificationService,
                                   WebSocketRateLimiter rateLimiter) {
        this.messageService = messageService;
        this.notificationService = notificationService;
        this.rateLimiter = rateLimiter;
    }

    @MessageMapping("/chat.send")
    public void sendMessage(@Valid @Payload SendMessageRequest request, Principal principal) {
        if (principal == null) {
            throw new ForbiddenOperationException("Chưa xác thực.");
        }
        String username = principal.getName();
        if (!rateLimiter.allow(username)) {
            notificationService.sendErrorToUser(username, "RATE_LIMIT",
                    "Bạn gửi tin nhắn quá nhanh. Vui lòng chờ vài giây rồi thử lại.");
            return;
        }
        messageService.sendTextMessage(username, request);
    }

    @MessageMapping("/chat.typing")
    public void typing(@Valid @Payload TypingRequest request, Principal principal) {
        if (principal == null) return;
        messageService.handleTyping(principal.getName(), request);
    }

    @MessageMapping("/chat.read")
    public void markRead(@Valid @Payload ReadReceiptRequest request, Principal principal) {
        if (principal == null) return;
        messageService.markAsRead(request.conversationId(), principal.getName());
    }

    @MessageExceptionHandler({BadRequestException.class, ForbiddenOperationException.class, ResourceNotFoundException.class})
    public void handleDomainError(RuntimeException ex, Principal principal) {
        if (principal != null) {
            notificationService.sendErrorToUser(principal.getName(), "CHAT_ERROR", ex.getMessage());
        }
    }

    @MessageExceptionHandler(Exception.class)
    public void handleUnexpectedError(Exception ex, Principal principal) {
        log.warn("WebSocket message error for user={}: {}", principal != null ? principal.getName() : "anon", ex.getMessage());
        if (principal != null) {
            notificationService.sendErrorToUser(principal.getName(), "VALIDATION_OR_SERVER_ERROR",
                    "Không thể xử lý yêu cầu. Vui lòng kiểm tra nội dung tin nhắn.");
        }
    }
}
