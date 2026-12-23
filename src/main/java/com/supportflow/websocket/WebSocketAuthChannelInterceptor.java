package com.supportflow.websocket;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.ChannelInterceptor;
import org.springframework.messaging.support.MessageHeaderAccessor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Component;

import java.security.Principal;
import java.util.Set;

/**
 * Enforces STOMP-level authentication and authorization for CONNECT, SUBSCRIBE, and SEND frames.
 * Prevents unauthenticated access, cross-user eavesdropping, and unauthorized topic subscriptions.
 */
@Component
public class WebSocketAuthChannelInterceptor implements ChannelInterceptor {

    private static final Logger log = LoggerFactory.getLogger(WebSocketAuthChannelInterceptor.class);

    private static final Set<String> ALLOWED_USER_QUEUES = Set.of(
            "/user/queue/messages",
            "/user/queue/typing",
            "/user/queue/receipts",
            "/user/queue/conversations",
            "/user/queue/errors"
    );

    @Override
    public Message<?> preSend(Message<?> message, MessageChannel channel) {
        StompHeaderAccessor accessor = MessageHeaderAccessor.getAccessor(message, StompHeaderAccessor.class);
        if (accessor == null || accessor.getCommand() == null) {
            return message;
        }

        StompCommand command = accessor.getCommand();
        Principal user = accessor.getUser();

        if (command == StompCommand.CONNECT) {
            if (user == null) {
                log.warn("Rejected unauthenticated STOMP CONNECT attempt");
                throw new AccessDeniedException("Yêu cầu đăng nhập để kết nối WebSocket.");
            }
            return message;
        }

        if (command == StompCommand.SUBSCRIBE) {
            if (user == null) {
                throw new AccessDeniedException("Chưa xác thực.");
            }
            String dest = accessor.getDestination();
            if (dest == null || dest.isBlank()) {
                throw new AccessDeniedException("Destination không hợp lệ.");
            }

            if (ALLOWED_USER_QUEUES.contains(dest) || "/topic/presence".equals(dest)) {
                return message;
            }

            if ("/topic/agent.queue".equals(dest)) {
                if (hasRole(user, "ROLE_AGENT") || hasRole(user, "ROLE_ADMIN")) {
                    return message;
                }
                log.warn("Rejected SUBSCRIBE to {} by unauthorized user={}", dest, user.getName());
                throw new AccessDeniedException("Chỉ nhân viên hỗ trợ mới được phép đăng ký hàng đợi.");
            }

            log.warn("Rejected SUBSCRIBE to disallowed destination={} by user={}", dest, user.getName());
            throw new AccessDeniedException("Không được phép đăng ký kênh này: " + dest);
        }

        if (command == StompCommand.SEND) {
            if (user == null) {
                throw new AccessDeniedException("Chưa xác thực.");
            }
            String dest = accessor.getDestination();
            if (dest == null || !dest.startsWith("/app/")) {
                log.warn("Rejected SEND to non-/app destination={} by user={}", dest, user.getName());
                throw new AccessDeniedException("Chỉ được phép gửi tin nhắn tới /app/**.");
            }
        }

        return message;
    }

    private boolean hasRole(Principal principal, String role) {
        if (principal instanceof Authentication auth) {
            return auth.getAuthorities().stream().anyMatch(a -> role.equals(a.getAuthority()));
        }
        return false;
    }
}
