package com.supportflow.dto;

import com.supportflow.entity.Conversation;
import com.supportflow.entity.ConversationStatus;

import java.time.Instant;

public record ConversationDto(
        Long id,
        UserSummaryDto customer,
        UserSummaryDto agent,
        String subject,
        String orderCode,
        ConversationStatus status,
        String lastMessagePreview,
        Instant lastMessageAt,
        int unreadCustomerCount,
        int unreadAgentCount,
        Instant createdAt,
        Instant acceptedAt,
        Instant closedAt,
        String closedByUsername,
        RatingDto rating
) {
    public static ConversationDto from(Conversation c, boolean customerOnline, boolean agentOnline, RatingDto rating) {
        return new ConversationDto(
                c.getId(),
                UserSummaryDto.from(c.getCustomer(), customerOnline),
                UserSummaryDto.from(c.getAgent(), agentOnline),
                c.getSubject(),
                c.getOrderCode(),
                c.getStatus(),
                c.getLastMessagePreview(),
                c.getLastMessageAt(),
                c.getUnreadCustomerCount(),
                c.getUnreadAgentCount(),
                c.getCreatedAt(),
                c.getAcceptedAt(),
                c.getClosedAt(),
                c.getClosedBy() != null ? c.getClosedBy().getUsername() : null,
                rating
        );
    }
}
