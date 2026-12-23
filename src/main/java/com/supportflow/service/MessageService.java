package com.supportflow.service;

import com.supportflow.config.AppProperties;
import com.supportflow.dto.*;
import com.supportflow.entity.*;
import com.supportflow.exception.BadRequestException;
import com.supportflow.repository.ConversationRepository;
import com.supportflow.repository.MessageRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.*;

@Service
public class MessageService {

    private static final Logger log = LoggerFactory.getLogger(MessageService.class);

    private final MessageRepository messageRepository;
    private final ConversationRepository conversationRepository;
    private final ConversationService conversationService;
    private final UserService userService;
    private final RealtimeNotificationService notificationService;
    private final AppProperties appProperties;

    public MessageService(MessageRepository messageRepository,
                          ConversationRepository conversationRepository,
                          ConversationService conversationService,
                          UserService userService,
                          RealtimeNotificationService notificationService,
                          AppProperties appProperties) {
        this.messageRepository = messageRepository;
        this.conversationRepository = conversationRepository;
        this.conversationService = conversationService;
        this.userService = userService;
        this.notificationService = notificationService;
        this.appProperties = appProperties;
    }

    /**
     * Validates, persists FIRST (with idempotency via clientMessageId), then pushes via STOMP private queues.
     * Sender identity is ALWAYS derived from the authenticated Principal username.
     */
    @Transactional
    public MessageDto sendTextMessage(String authenticatedUsername, SendMessageRequest req) {
        String content = req.content() == null ? "" : req.content().trim();
        if (content.isEmpty()) {
            throw new BadRequestException("Nội dung tin nhắn không được để trống.");
        }
        if (content.length() > appProperties.getChat().getMaxMessageLength()) {
            throw new BadRequestException("Nội dung tin nhắn vượt quá " + appProperties.getChat().getMaxMessageLength() + " ký tự.");
        }

        User sender = userService.getByUsername(authenticatedUsername);
        Conversation conversation = conversationService.loadWithParticipants(req.conversationId());
        conversationService.assertCanSendMessage(conversation, sender);

        String clientMessageId = (req.clientMessageId() != null && !req.clientMessageId().isBlank())
                ? req.clientMessageId().trim()
                : UUID.randomUUID().toString();

        // Idempotency check: prevent duplicate messages on client retry/reconnect
        Optional<Message> existing = messageRepository.findByConversationIdAndClientMessageId(conversation.getId(), clientMessageId);
        if (existing.isPresent()) {
            log.debug("Duplicate clientMessageId={} ignored for conversation #{}", clientMessageId, conversation.getId());
            return MessageDto.from(existing.get());
        }

        Message message = new Message();
        message.setConversation(conversation);
        message.setSender(sender);
        message.setClientMessageId(clientMessageId);
        message.setContent(content);
        message.setMessageType(MessageType.TEXT);
        message.setStatus(MessageStatus.SAVED);

        Message saved;
        try {
            saved = messageRepository.saveAndFlush(message);
        } catch (DataIntegrityViolationException ex) {
            return messageRepository.findByConversationIdAndClientMessageId(conversation.getId(), clientMessageId)
                    .map(MessageDto::from)
                    .orElseThrow(() -> ex);
        }

        updateConversationAfterMessage(conversation, sender, content, saved.getCreatedAt());
        MessageDto dto = MessageDto.from(saved);
        dispatchMessageEvent(conversation, dto);
        return dto;
    }

    @Transactional
    public MessageDto saveImageMessage(String authenticatedUsername,
                                       Long conversationId,
                                       String caption,
                                       String clientMessageId,
                                       String originalFilename,
                                       String storedFilename,
                                       String contentType,
                                       long fileSize) {
        User sender = userService.getByUsername(authenticatedUsername);
        Conversation conversation = conversationService.loadWithParticipants(conversationId);
        conversationService.assertCanSendMessage(conversation, sender);

        String msgClientId = (clientMessageId != null && !clientMessageId.isBlank())
                ? clientMessageId.trim()
                : "img-" + UUID.randomUUID();

        Optional<Message> existing = messageRepository.findByConversationIdAndClientMessageId(conversation.getId(), msgClientId);
        if (existing.isPresent()) {
            return MessageDto.from(existing.get());
        }

        String safeCaption = (caption == null || caption.isBlank()) ? "Đã gửi một hình ảnh" : caption.trim();
        if (safeCaption.length() > appProperties.getChat().getMaxMessageLength()) {
            safeCaption = safeCaption.substring(0, appProperties.getChat().getMaxMessageLength());
        }

        Message message = new Message();
        message.setConversation(conversation);
        message.setSender(sender);
        message.setClientMessageId(msgClientId);
        message.setContent(safeCaption);
        message.setMessageType(MessageType.IMAGE);
        message.setStatus(MessageStatus.SAVED);

        Attachment attachment = new Attachment();
        attachment.setMessage(message);
        attachment.setOriginalFilename(originalFilename);
        attachment.setStoredFilename(storedFilename);
        attachment.setContentType(contentType);
        attachment.setFileSize(fileSize);
        message.setAttachment(attachment);

        Message saved = messageRepository.saveAndFlush(message);
        updateConversationAfterMessage(conversation, sender, "📷 " + safeCaption, saved.getCreatedAt());

        MessageDto dto = MessageDto.from(saved);
        dispatchMessageEvent(conversation, dto);
        return dto;
    }

    @Transactional(readOnly = true)
    public MessagePageDto getPagedMessages(Long conversationId, String username, int page, int size) {
        User user = userService.getByUsername(username);
        Conversation conversation = conversationService.loadWithParticipants(conversationId);
        conversationService.assertCanAccessPrivateMessages(conversation, user);

        int safePage = Math.max(page, 0);
        int safeSize = Math.min(Math.max(size, 5), 100);
        Page<Message> result = messageRepository.findPageByConversationId(conversationId, PageRequest.of(safePage, safeSize));

        List<MessageDto> chronological = new ArrayList<>(result.getContent().stream().map(MessageDto::from).toList());
        Collections.reverse(chronological);

        return new MessagePageDto(
                chronological,
                result.getNumber(),
                result.getSize(),
                result.getTotalElements(),
                result.getTotalPages(),
                result.hasNext()
        );
    }

    @Transactional(readOnly = true)
    public List<MessageDto> getMissedMessages(Long conversationId, Long afterId, String username) {
        User user = userService.getByUsername(username);
        Conversation conversation = conversationService.loadWithParticipants(conversationId);
        conversationService.assertCanAccessPrivateMessages(conversation, user);

        long safeAfter = afterId == null ? 0L : afterId;
        return messageRepository.findMissedMessages(conversationId, safeAfter).stream()
                .map(MessageDto::from)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<MessageDto> getAllForExport(Long conversationId, String username) {
        User user = userService.getByUsername(username);
        Conversation conversation = conversationService.loadWithParticipants(conversationId);
        conversationService.assertCanAccessPrivateMessages(conversation, user);

        return messageRepository.findAllByConversationIdOrderByIdAsc(conversationId).stream()
                .map(MessageDto::from)
                .toList();
    }

    @Transactional
    public ReadReceiptEvent markAsRead(Long conversationId, String readerUsername) {
        User reader = userService.getByUsername(readerUsername);
        Conversation conversation = conversationService.loadWithParticipants(conversationId);
        conversationService.assertCanAccessPrivateMessages(conversation, reader);

        boolean readerIsCustomer = conversation.getCustomer().getId().equals(reader.getId());
        // Do NOT mark a WAITING conversation's messages as READ before an agent actually accepts it.
        if (!readerIsCustomer && conversation.getStatus() == ConversationStatus.WAITING && conversation.getAgent() == null) {
            return new ReadReceiptEvent(conversationId, readerUsername, 0, Instant.now());
        }

        Instant now = Instant.now();
        int updated = messageRepository.markUnreadMessagesAsRead(conversationId, reader.getId(), now);

        if (readerIsCustomer && conversation.getUnreadCustomerCount() > 0) {
            conversation.setUnreadCustomerCount(0);
            conversationRepository.save(conversation);
        } else if (!readerIsCustomer && conversation.getUnreadAgentCount() > 0) {
            conversation.setUnreadAgentCount(0);
            conversationRepository.save(conversation);
        }

        ReadReceiptEvent event = new ReadReceiptEvent(conversationId, readerUsername, updated, now);
        if (updated > 0) {
            if (readerIsCustomer && conversation.getAgent() != null) {
                notificationService.sendReadReceiptToUser(conversation.getAgent().getUsername(), event);
            } else if (!readerIsCustomer) {
                notificationService.sendReadReceiptToUser(conversation.getCustomer().getUsername(), event);
            }
        }
        return event;
    }

    public void handleTyping(String authenticatedUsername, TypingRequest req) {
        User sender = userService.getByUsername(authenticatedUsername);
        Conversation conversation = conversationService.loadWithParticipants(req.conversationId());
        conversationService.assertCanAccessPrivateMessages(conversation, sender);
        if (conversation.getStatus() == ConversationStatus.CLOSED) {
            return;
        }

        TypingEvent event = new TypingEvent(
                conversation.getId(),
                sender.getUsername(),
                sender.getFullName(),
                sender.getPrimaryRole(),
                req.typing(),
                Instant.now()
        );

        boolean senderIsCustomer = conversation.getCustomer().getId().equals(sender.getId());
        if (senderIsCustomer) {
            if (conversation.getAgent() != null) {
                notificationService.sendTypingToUser(conversation.getAgent().getUsername(), event);
            }
        } else {
            notificationService.sendTypingToUser(conversation.getCustomer().getUsername(), event);
        }
    }

    private void updateConversationAfterMessage(Conversation conversation, User sender, String previewText, Instant msgTime) {
        String truncated = ConversationService.truncatePreview(previewText);
        boolean senderIsCustomer = conversation.getCustomer().getId().equals(sender.getId());
        // Update metadata strictly via atomic JPQL UPDATE without mutating the managed entity,
        // preventing Hibernate dirty-checking from triggering optimistic-lock conflicts at commit.
        if (senderIsCustomer) {
            conversationRepository.recordCustomerMessage(conversation.getId(), truncated, msgTime);
        } else {
            conversationRepository.recordAgentMessage(conversation.getId(), truncated, msgTime);
        }
    }

    private void dispatchMessageEvent(Conversation conversation, MessageDto dto) {
        // Always route privately to the customer and the assigned agent (never broadcast!)
        notificationService.sendMessageToUser(conversation.getCustomer().getUsername(), dto);
        if (conversation.getAgent() != null) {
            notificationService.sendMessageToUser(conversation.getAgent().getUsername(), dto);
        } else if (conversation.getStatus() == ConversationStatus.WAITING) {
            // Notify waiting queue metadata update without exposing private message content
            ConversationDto convDto = conversationService.toDto(conversation);
            notificationService.broadcastAgentQueueEvent("UPDATED", convDto);
        }
    }
}
