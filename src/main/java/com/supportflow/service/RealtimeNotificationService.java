package com.supportflow.service;

import com.supportflow.dto.*;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.Instant;

/**
 * Centralizes all server-to-client STOMP message routing.
 * - Private chat data is ALWAYS delivered via user-specific queues (/user/queue/...).
 * - Dispatches run AFTER database transaction commit when inside an active transaction,
 *   preventing phantom messages if a commit rolls back or race conditions with uncommitted rows.
 */
@Service
public class RealtimeNotificationService {

    private final SimpMessagingTemplate messagingTemplate;

    public RealtimeNotificationService(SimpMessagingTemplate messagingTemplate) {
        this.messagingTemplate = messagingTemplate;
    }

    public void sendMessageToUser(String username, MessageDto dto) {
        if (username == null) return;
        runAfterCommit(() -> messagingTemplate.convertAndSendToUser(username, "/queue/messages", dto));
    }

    public void sendTypingToUser(String username, TypingEvent event) {
        if (username == null) return;
        messagingTemplate.convertAndSendToUser(username, "/queue/typing", event);
    }

    public void sendReadReceiptToUser(String username, ReadReceiptEvent event) {
        if (username == null) return;
        runAfterCommit(() -> messagingTemplate.convertAndSendToUser(username, "/queue/receipts", event));
    }

    public void sendConversationEventToUser(String username, String eventType, ConversationDto dto) {
        if (username == null) return;
        ConversationEvent payload = new ConversationEvent(eventType, dto, Instant.now());
        runAfterCommit(() -> messagingTemplate.convertAndSendToUser(username, "/queue/conversations", payload));
    }

    public void broadcastAgentQueueEvent(String eventType, ConversationDto dto) {
        ConversationEvent payload = new ConversationEvent(eventType, sanitizeForQueue(dto), Instant.now());
        runAfterCommit(() -> messagingTemplate.convertAndSend("/topic/agent.queue", payload));
    }

    public void sendErrorToUser(String username, String code, String message) {
        if (username == null) return;
        messagingTemplate.convertAndSendToUser(username, "/queue/errors",
                new ApiError(code, message, Instant.now()));
    }

    /**
     * Strips sensitive contact fields (email/phone) and private message preview text
     * before publishing queue metadata to /topic/agent.queue.
     * Unassigned agents only see enough metadata to decide whether to accept a WAITING request.
     */
    private ConversationDto sanitizeForQueue(ConversationDto dto) {
        if (dto == null) return null;
        UserSummaryDto c = dto.customer();
        UserSummaryDto safeCustomer = c == null ? null : new UserSummaryDto(
                c.id(), c.username(), "", c.fullName(), c.avatarColor(), null, c.role(), c.online(), c.active(), c.lastSeenAt()
        );
        String safePreview = dto.status() == com.supportflow.entity.ConversationStatus.WAITING
                ? "Khách hàng đang chờ hỗ trợ (" + dto.unreadAgentCount() + " tin nhắn)"
                : "";
        return new ConversationDto(
                dto.id(),
                safeCustomer,
                dto.agent(),
                dto.subject(),
                dto.orderCode(),
                dto.status(),
                safePreview,
                dto.lastMessageAt(),
                0,
                dto.unreadAgentCount(),
                dto.createdAt(),
                dto.acceptedAt(),
                dto.closedAt(),
                dto.closedByUsername(),
                null
        );
    }

    private void runAfterCommit(Runnable action) {
        if (TransactionSynchronizationManager.isSynchronizationActive()
                && TransactionSynchronizationManager.isActualTransactionActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    action.run();
                }
            });
        } else {
            action.run();
        }
    }
}
