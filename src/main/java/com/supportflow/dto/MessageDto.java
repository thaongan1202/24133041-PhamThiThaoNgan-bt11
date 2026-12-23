package com.supportflow.dto;

import com.supportflow.entity.Message;
import com.supportflow.entity.MessageStatus;
import com.supportflow.entity.MessageType;

import java.time.Instant;

public record MessageDto(
        Long id,
        Long conversationId,
        String clientMessageId,
        Long senderId,
        String senderUsername,
        String senderFullName,
        String senderRole,
        String senderAvatarColor,
        String content,
        MessageType messageType,
        MessageStatus status,
        AttachmentDto attachment,
        Instant createdAt,
        Instant readAt
) {
    public static MessageDto from(Message m) {
        return new MessageDto(
                m.getId(),
                m.getConversation().getId(),
                m.getClientMessageId(),
                m.getSender().getId(),
                m.getSender().getUsername(),
                m.getSender().getFullName(),
                m.getSender().getPrimaryRole(),
                m.getSender().getAvatarColor(),
                m.getContent(),
                m.getMessageType(),
                m.getStatus(),
                AttachmentDto.from(m.getAttachment()),
                m.getCreatedAt(),
                m.getReadAt()
        );
    }
}
