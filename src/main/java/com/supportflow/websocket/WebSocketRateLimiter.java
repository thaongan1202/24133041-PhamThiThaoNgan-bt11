package com.supportflow.websocket;

import com.supportflow.config.AppProperties;
import org.springframework.stereotype.Component;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Simple sliding-window per-user rate limiter for WebSocket chat messages.
 */
@Component
public class WebSocketRateLimiter {

    private static final long WINDOW_MS = 10_000L;

    private final AppProperties appProperties;
    private final Map<String, Deque<Long>> userTimestamps = new ConcurrentHashMap<>();

    public WebSocketRateLimiter(AppProperties appProperties) {
        this.appProperties = appProperties;
    }

    public boolean allow(String username) {
        long now = System.currentTimeMillis();
        int limit = appProperties.getWebsocket().getMessageRateLimitPer10s();
        Deque<Long> deque = userTimestamps.computeIfAbsent(username, k -> new ArrayDeque<>());

        synchronized (deque) {
            while (!deque.isEmpty() && now - deque.peekFirst() > WINDOW_MS) {
                deque.pollFirst();
            }
            if (deque.size() >= limit) {
                return false;
            }
            deque.addLast(now);
            return true;
        }
    }
}
