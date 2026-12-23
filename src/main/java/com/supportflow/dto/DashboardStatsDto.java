package com.supportflow.dto;

public record DashboardStatsDto(
        long totalConversations,
        long waitingConversations,
        long activeConversations,
        long closedConversations,
        long totalMessages,
        long totalAgents,
        int onlineAgents,
        double averageFirstResponseSeconds,
        double averageRating
) {}
