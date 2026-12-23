package com.supportflow.websocket;

import org.junit.jupiter.api.Test;
import org.springframework.messaging.Message;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.MessageBuilder;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

class WebSocketAuthChannelInterceptorTest {

    private final WebSocketAuthChannelInterceptor interceptor = new WebSocketAuthChannelInterceptor();

    private Message<?> buildFrame(StompCommand cmd, String destination, String username, String role) {
        StompHeaderAccessor accessor = StompHeaderAccessor.create(cmd);
        if (destination != null) accessor.setDestination(destination);
        if (username != null) {
            accessor.setUser(new UsernamePasswordAuthenticationToken(
                    username, "N/A", List.of(new SimpleGrantedAuthority(role))));
        }
        return MessageBuilder.createMessage(new byte[0], accessor.getMessageHeaders());
    }

    @Test
    void unauthenticatedConnectIsRejected() {
        Message<?> frame = buildFrame(StompCommand.CONNECT, null, null, null);
        assertThrows(AccessDeniedException.class, () -> interceptor.preSend(frame, null));
    }

    @Test
    void authenticatedConnectIsAllowed() {
        Message<?> frame = buildFrame(StompCommand.CONNECT, null, "customer1", "ROLE_CUSTOMER");
        assertDoesNotThrow(() -> interceptor.preSend(frame, null));
    }

    @Test
    void customerCannotSubscribeToAgentQueue() {
        Message<?> frame = buildFrame(StompCommand.SUBSCRIBE, "/topic/agent.queue", "customer1", "ROLE_CUSTOMER");
        assertThrows(AccessDeniedException.class, () -> interceptor.preSend(frame, null));
    }

    @Test
    void agentCanSubscribeToAgentQueue() {
        Message<?> frame = buildFrame(StompCommand.SUBSCRIBE, "/topic/agent.queue", "agent1", "ROLE_AGENT");
        assertDoesNotThrow(() -> interceptor.preSend(frame, null));
    }

    @Test
    void customerCannotSubscribeToAnotherUsersQueue() {
        Message<?> frame = buildFrame(StompCommand.SUBSCRIBE, "/user/customer2/queue/messages", "customer1", "ROLE_CUSTOMER");
        assertThrows(AccessDeniedException.class, () -> interceptor.preSend(frame, null));
    }

    @Test
    void userCanSubscribeToOwnPrivateQueue() {
        Message<?> frame = buildFrame(StompCommand.SUBSCRIBE, "/user/queue/messages", "customer1", "ROLE_CUSTOMER");
        assertDoesNotThrow(() -> interceptor.preSend(frame, null));
    }

    @Test
    void cannotSendDirectlyToTopic() {
        Message<?> frame = buildFrame(StompCommand.SEND, "/topic/agent.queue", "customer1", "ROLE_CUSTOMER");
        assertThrows(AccessDeniedException.class, () -> interceptor.preSend(frame, null));
    }

    @Test
    void canSendToAppDestination() {
        Message<?> frame = buildFrame(StompCommand.SEND, "/app/chat.send", "customer1", "ROLE_CUSTOMER");
        assertDoesNotThrow(() -> interceptor.preSend(frame, null));
    }
}
