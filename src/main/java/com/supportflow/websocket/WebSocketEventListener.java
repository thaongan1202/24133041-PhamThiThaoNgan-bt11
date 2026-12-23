package com.supportflow.websocket;

import com.supportflow.security.CustomUserDetails;
import com.supportflow.service.PresenceService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.event.EventListener;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.messaging.SessionConnectedEvent;
import org.springframework.web.socket.messaging.SessionDisconnectEvent;

import java.security.Principal;

@Component
public class WebSocketEventListener {

    private static final Logger log = LoggerFactory.getLogger(WebSocketEventListener.class);

    private final PresenceService presenceService;

    public WebSocketEventListener(PresenceService presenceService) {
        this.presenceService = presenceService;
    }

    @EventListener
    public void handleSessionConnected(SessionConnectedEvent event) {
        StompHeaderAccessor accessor = StompHeaderAccessor.wrap(event.getMessage());
        String sessionId = accessor.getSessionId();
        Principal principal = accessor.getUser();
        if (principal == null) return;

        String role = "CUSTOMER";
        if (principal instanceof Authentication auth && auth.getPrincipal() instanceof CustomUserDetails details) {
            role = details.getPrimaryRole();
        }
        presenceService.registerSession(sessionId, principal.getName(), role);
        log.debug("WebSocket connected: user={}, sessionId={}", principal.getName(), sessionId);
    }

    @EventListener
    public void handleSessionDisconnected(SessionDisconnectEvent event) {
        String sessionId = event.getSessionId();
        presenceService.unregisterSession(sessionId);
        log.debug("WebSocket disconnected: sessionId={}", sessionId);
    }
}
