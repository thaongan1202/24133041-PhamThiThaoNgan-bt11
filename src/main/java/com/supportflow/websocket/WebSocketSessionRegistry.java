package com.supportflow.websocket;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.WebSocketSession;

import java.io.IOException;
import java.security.Principal;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Tracks live low-level WebSocketSession instances per authenticated username
 * so the server can immediately terminate connections on logout or account lockout
 * (OWASP WebSocket Security Cheat Sheet recommendation).
 */
@Component
public class WebSocketSessionRegistry {

    private static final Logger log = LoggerFactory.getLogger(WebSocketSessionRegistry.class);

    private final ConcurrentHashMap<String, Set<WebSocketSession>> sessionsByUser = new ConcurrentHashMap<>();

    public void register(WebSocketSession session) {
        Principal principal = session.getPrincipal();
        if (principal == null || principal.getName() == null) return;
        String username = principal.getName();
        sessionsByUser.compute(username, (u, existing) -> {
            Set<WebSocketSession> set = (existing != null) ? existing : ConcurrentHashMap.newKeySet();
            set.add(session);
            return set;
        });
    }

    public void unregister(WebSocketSession session) {
        Principal principal = session.getPrincipal();
        if (principal == null || principal.getName() == null) return;
        String username = principal.getName();
        sessionsByUser.computeIfPresent(username, (u, existing) -> {
            existing.remove(session);
            return existing.isEmpty() ? null : existing;
        });
    }

    public int closeAllForUser(String username, CloseStatus status) {
        if (username == null) return 0;
        Set<WebSocketSession> sessions = sessionsByUser.remove(username);
        if (sessions == null || sessions.isEmpty()) return 0;

        int closed = 0;
        for (WebSocketSession session : sessions) {
            if (session.isOpen()) {
                try {
                    session.close(status);
                    closed++;
                } catch (IOException ex) {
                    log.debug("Failed to close WebSocket session {} for user={}: {}", session.getId(), username, ex.getMessage());
                }
            }
        }
        if (closed > 0) {
            log.info("Force-closed {} WebSocket session(s) for user={} (reason={})", closed, username, status.getReason());
        }
        return closed;
    }

    public int getActiveSessionCount(String username) {
        Set<WebSocketSession> sessions = sessionsByUser.get(username);
        return sessions == null ? 0 : (int) sessions.stream().filter(WebSocketSession::isOpen).count();
    }
}
