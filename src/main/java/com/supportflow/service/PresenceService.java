package com.supportflow.service;

import com.supportflow.dto.PresenceEvent;
import com.supportflow.repository.UserRepository;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Tracks online/offline presence across multiple browser tabs per user.
 * Uses per-user atomic map updates so concurrent connect/disconnect events cannot race.
 */
@Service
public class PresenceService {

    private final Map<String, Set<String>> userSessions = new ConcurrentHashMap<>();
    private final Map<String, String> userRoles = new ConcurrentHashMap<>();
    private final Map<String, String> sessionToUser = new ConcurrentHashMap<>();

    private final SimpMessagingTemplate messagingTemplate;
    private final UserRepository userRepository;

    public PresenceService(SimpMessagingTemplate messagingTemplate, UserRepository userRepository) {
        this.messagingTemplate = messagingTemplate;
        this.userRepository = userRepository;
    }

    public void registerSession(String sessionId, String username, String role) {
        if (sessionId == null || username == null) return;
        sessionToUser.put(sessionId, username);
        userRoles.put(username, role);

        AtomicBoolean becameOnline = new AtomicBoolean(false);
        userSessions.compute(username, (user, existing) -> {
            if (existing == null || existing.isEmpty()) {
                becameOnline.set(true);
                Set<String> set = ConcurrentHashMap.newKeySet();
                set.add(sessionId);
                return set;
            }
            existing.add(sessionId);
            return existing;
        });

        if (becameOnline.get()) {
            broadcastPresence(username, role, true);
        }
    }

    @Transactional
    public void unregisterSession(String sessionId) {
        if (sessionId == null) return;
        String username = sessionToUser.remove(sessionId);
        if (username == null) return;

        AtomicBoolean becameOffline = new AtomicBoolean(false);
        userSessions.computeIfPresent(username, (user, existing) -> {
            existing.remove(sessionId);
            if (existing.isEmpty()) {
                becameOffline.set(true);
                return null;
            }
            return existing;
        });

        if (becameOffline.get()) {
            String role = userRoles.getOrDefault(username, "CUSTOMER");
            updateLastSeen(username);
            broadcastPresence(username, role, false);
        }
    }

    public boolean isOnline(String username) {
        if (username == null) return false;
        Set<String> sessions = userSessions.get(username);
        return sessions != null && !sessions.isEmpty();
    }

    public int getOnlineAgentCount() {
        int count = 0;
        for (Map.Entry<String, Set<String>> entry : userSessions.entrySet()) {
            if (!entry.getValue().isEmpty()) {
                String role = userRoles.get(entry.getKey());
                if ("AGENT".equals(role) || "ADMIN".equals(role)) {
                    count++;
                }
            }
        }
        return count;
    }

    public List<String> getOnlineUsernames() {
        return userSessions.entrySet().stream()
                .filter(e -> !e.getValue().isEmpty())
                .map(Map.Entry::getKey)
                .sorted()
                .toList();
    }

    public PresenceEvent snapshotFor(String username, String role) {
        return new PresenceEvent(
                username,
                role,
                isOnline(username),
                getOnlineAgentCount(),
                getOnlineUsernames(),
                Instant.now()
        );
    }

    private void broadcastPresence(String username, String role, boolean online) {
        PresenceEvent event = new PresenceEvent(
                username,
                role,
                online,
                getOnlineAgentCount(),
                getOnlineUsernames(),
                Instant.now()
        );
        messagingTemplate.convertAndSend("/topic/presence", event);
    }

    private void updateLastSeen(String username) {
        userRepository.findByUsername(username).ifPresent(user -> {
            user.setLastSeenAt(Instant.now());
            userRepository.save(user);
        });
    }
}
