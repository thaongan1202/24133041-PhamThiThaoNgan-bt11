package com.supportflow.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.ArrayList;
import java.util.List;

@ConfigurationProperties(prefix = "app")
public class AppProperties {

    private final Websocket websocket = new Websocket();
    private final Chat chat = new Chat();
    private final Upload upload = new Upload();
    private final Seed seed = new Seed();

    public Websocket getWebsocket() {
        return websocket;
    }

    public Chat getChat() {
        return chat;
    }

    public Upload getUpload() {
        return upload;
    }

    public Seed getSeed() {
        return seed;
    }

    public static class Websocket {
        private List<String> allowedOrigins = new ArrayList<>(List.of("http://localhost:8080", "http://127.0.0.1:8080"));
        private long heartbeatOutgoingMs = 10000;
        private long heartbeatIncomingMs = 10000;
        private int messageRateLimitPer10s = 20;

        public List<String> getAllowedOrigins() {
            return allowedOrigins;
        }

        public void setAllowedOrigins(List<String> allowedOrigins) {
            this.allowedOrigins = allowedOrigins;
        }

        public long getHeartbeatOutgoingMs() {
            return heartbeatOutgoingMs;
        }

        public void setHeartbeatOutgoingMs(long heartbeatOutgoingMs) {
            this.heartbeatOutgoingMs = heartbeatOutgoingMs;
        }

        public long getHeartbeatIncomingMs() {
            return heartbeatIncomingMs;
        }

        public void setHeartbeatIncomingMs(long heartbeatIncomingMs) {
            this.heartbeatIncomingMs = heartbeatIncomingMs;
        }

        public int getMessageRateLimitPer10s() {
            return messageRateLimitPer10s;
        }

        public void setMessageRateLimitPer10s(int messageRateLimitPer10s) {
            this.messageRateLimitPer10s = messageRateLimitPer10s;
        }
    }

    public static class Chat {
        private int maxMessageLength = 2000;
        private int defaultPageSize = 30;

        public int getMaxMessageLength() {
            return maxMessageLength;
        }

        public void setMaxMessageLength(int maxMessageLength) {
            this.maxMessageLength = maxMessageLength;
        }

        public int getDefaultPageSize() {
            return defaultPageSize;
        }

        public void setDefaultPageSize(int defaultPageSize) {
            this.defaultPageSize = defaultPageSize;
        }
    }

    public static class Upload {
        private String dir = "./uploads";
        private long maxSizeBytes = 5_242_880L;
        private List<String> allowedContentTypes = new ArrayList<>(
                List.of("image/jpeg", "image/png", "image/webp", "image/gif")
        );

        public String getDir() {
            return dir;
        }

        public void setDir(String dir) {
            this.dir = dir;
        }

        public long getMaxSizeBytes() {
            return maxSizeBytes;
        }

        public void setMaxSizeBytes(long maxSizeBytes) {
            this.maxSizeBytes = maxSizeBytes;
        }

        public List<String> getAllowedContentTypes() {
            return allowedContentTypes;
        }

        public void setAllowedContentTypes(List<String> allowedContentTypes) {
            this.allowedContentTypes = allowedContentTypes;
        }
    }

    public static class Seed {
        private boolean demoData = true;

        public boolean isDemoData() {
            return demoData;
        }

        public void setDemoData(boolean demoData) {
            this.demoData = demoData;
        }
    }
}
