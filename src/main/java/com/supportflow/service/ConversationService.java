package com.supportflow.service;

import com.supportflow.dto.*;
import com.supportflow.entity.*;
import com.supportflow.exception.BadRequestException;
import com.supportflow.exception.ConflictException;
import com.supportflow.exception.ForbiddenOperationException;
import com.supportflow.exception.ResourceNotFoundException;
import com.supportflow.repository.ConversationRepository;
import com.supportflow.repository.MessageRepository;
import com.supportflow.repository.RatingRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Service
public class ConversationService {

    private static final Logger log = LoggerFactory.getLogger(ConversationService.class);

    private final ConversationRepository conversationRepository;
    private final MessageRepository messageRepository;
    private final RatingRepository ratingRepository;
    private final UserService userService;
    private final PresenceService presenceService;
    private final RealtimeNotificationService notificationService;

    public ConversationService(ConversationRepository conversationRepository,
                               MessageRepository messageRepository,
                               RatingRepository ratingRepository,
                               UserService userService,
                               PresenceService presenceService,
                               RealtimeNotificationService notificationService) {
        this.conversationRepository = conversationRepository;
        this.messageRepository = messageRepository;
        this.ratingRepository = ratingRepository;
        this.userService = userService;
        this.presenceService = presenceService;
        this.notificationService = notificationService;
    }

    @Transactional
    public ConversationDto createConversation(String customerUsername, CreateConversationRequest req) {
        User customer = userService.getByUsername(customerUsername);
        if (!customer.hasRole(RoleName.ROLE_CUSTOMER) && !customer.hasRole(RoleName.ROLE_ADMIN)) {
            throw new ForbiddenOperationException("Chỉ tài khoản khách hàng mới có thể tạo yêu cầu hỗ trợ.");
        }

        Instant now = Instant.now();
        String initialContent = req.initialMessage().trim();
        String subject = req.subject().trim();
        String orderCode = req.orderCode() != null && !req.orderCode().isBlank() ? req.orderCode().trim().toUpperCase() : null;

        Conversation conversation = new Conversation();
        conversation.setCustomer(customer);
        conversation.setSubject(subject);
        conversation.setOrderCode(orderCode);
        conversation.setStatus(ConversationStatus.WAITING);
        conversation.setLastMessagePreview(truncatePreview(initialContent));
        conversation.setLastMessageAt(now);
        conversation.setUnreadAgentCount(1);
        conversation.setUnreadCustomerCount(0);
        Conversation saved = conversationRepository.save(conversation);

        String clientMsgId = (req.clientMessageId() != null && !req.clientMessageId().isBlank())
                ? req.clientMessageId().trim()
                : "init-" + UUID.randomUUID();

        Message firstMessage = new Message();
        firstMessage.setConversation(saved);
        firstMessage.setSender(customer);
        firstMessage.setClientMessageId(clientMsgId);
        firstMessage.setContent(initialContent);
        firstMessage.setMessageType(MessageType.TEXT);
        firstMessage.setStatus(MessageStatus.SAVED);
        messageRepository.save(firstMessage);

        ConversationDto dto = toDto(saved);

        // Push to customer's private queue & notify online agents that a WAITING conversation arrived
        notificationService.sendConversationEventToUser(customer.getUsername(), "CREATED", dto);
        notificationService.broadcastAgentQueueEvent("CREATED", dto);

        log.info("Conversation #{} created by customer={}", saved.getId(), customer.getUsername());
        return dto;
    }

    @Transactional(readOnly = true)
    public List<ConversationDto> listForUser(String username, String statusFilter, String search) {
        User user = userService.getByUsername(username);
        List<Conversation> conversations;

        if (user.hasRole(RoleName.ROLE_ADMIN)) {
            conversations = conversationRepository.findAllWithParticipants();
        } else if (user.hasRole(RoleName.ROLE_AGENT)) {
            conversations = conversationRepository.findForAgentDashboard(user.getId());
        } else {
            conversations = conversationRepository.findByCustomerIdOrderByLastActivity(user.getId());
        }

        String normStatus = statusFilter != null ? statusFilter.trim().toUpperCase() : "";
        String normSearch = search != null ? search.trim().toLowerCase() : "";

        return conversations.stream()
                .filter(c -> normStatus.isEmpty() || "ALL".equals(normStatus) || c.getStatus().name().equals(normStatus))
                .filter(c -> normSearch.isEmpty() || matchesSearch(c, normSearch))
                .map(c -> toDtoForViewer(c, user))
                .toList();
    }

    @Transactional(readOnly = true)
    public ConversationDto getDetail(Long conversationId, String username) {
        User user = userService.getByUsername(username);
        Conversation conversation = loadWithParticipants(conversationId);
        assertCanViewConversation(conversation, user);
        return toDtoForViewer(conversation, user);
    }

    /**
     * Concurrency-safe atomic accept.
     * Guarantees only ONE agent succeeds when multiple agents click "Accept" simultaneously.
     */
    @Transactional
    public ConversationDto acceptConversation(Long conversationId, String agentUsername) {
        User agent = userService.getByUsername(agentUsername);
        if (!agent.hasRole(RoleName.ROLE_AGENT) && !agent.hasRole(RoleName.ROLE_ADMIN)) {
            throw new ForbiddenOperationException("Chỉ nhân viên hỗ trợ mới có thể nhận cuộc hội thoại.");
        }

        Instant now = Instant.now();
        int updated = conversationRepository.atomicAcceptConversation(conversationId, agent.getId(), now);
        if (updated == 0) {
            Conversation existing = conversationRepository.findByIdWithParticipants(conversationId)
                    .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy cuộc hội thoại #" + conversationId));
            if (existing.getStatus() == ConversationStatus.CLOSED) {
                throw new ConflictException("Cuộc hội thoại đã kết thúc.");
            }
            String owner = existing.getAgent() != null ? existing.getAgent().getFullName() : "nhân viên khác";
            throw new ConflictException("Cuộc hội thoại đã được tiếp nhận bởi " + owner + ".");
        }

        Conversation accepted = loadWithParticipants(conversationId);

        // Save system message indicating agent joined
        Message sysMsg = new Message();
        sysMsg.setConversation(accepted);
        sysMsg.setSender(agent);
        sysMsg.setClientMessageId("sys-accept-" + UUID.randomUUID());
        sysMsg.setContent("Nhân viên " + agent.getFullName() + " đã tham gia hỗ trợ cuộc hội thoại.");
        sysMsg.setMessageType(MessageType.SYSTEM);
        sysMsg.setStatus(MessageStatus.SAVED);
        Message savedSys = messageRepository.save(sysMsg);

        ConversationDto dto = toDto(accepted);
        MessageDto sysDto = MessageDto.from(savedSys);

        // Notify customer, assigned agent, and remove from waiting queue for other agents
        notificationService.sendConversationEventToUser(accepted.getCustomer().getUsername(), "ACCEPTED", dto);
        notificationService.sendConversationEventToUser(agent.getUsername(), "ACCEPTED", dto);
        notificationService.sendMessageToUser(accepted.getCustomer().getUsername(), sysDto);
        notificationService.sendMessageToUser(agent.getUsername(), sysDto);
        notificationService.broadcastAgentQueueEvent("ACCEPTED", dto);

        log.info("Conversation #{} accepted atomically by agent={}", conversationId, agent.getUsername());
        return dto;
    }

    @Transactional
    public ConversationDto closeConversation(Long conversationId, String username) {
        User actor = userService.getByUsername(username);
        Conversation conversation = loadWithParticipants(conversationId);
        assertCanCloseConversation(conversation, actor);

        if (conversation.getStatus() == ConversationStatus.CLOSED) {
            throw new ConflictException("Cuộc hội thoại đã được đóng trước đó.");
        }

        boolean wasWaiting = conversation.getStatus() == ConversationStatus.WAITING && conversation.getAgent() == null;
        Instant now = Instant.now();
        conversation.setStatus(ConversationStatus.CLOSED);
        conversation.setClosedAt(now);
        conversation.setClosedBy(actor);
        conversation.setLastMessageAt(now);
        conversationRepository.save(conversation);

        Message sysMsg = new Message();
        sysMsg.setConversation(conversation);
        sysMsg.setSender(actor);
        sysMsg.setClientMessageId("sys-close-" + UUID.randomUUID());
        sysMsg.setContent("Cuộc hội thoại đã được kết thúc bởi " + actor.getFullName() + ".");
        sysMsg.setMessageType(MessageType.SYSTEM);
        sysMsg.setStatus(MessageStatus.SAVED);
        Message savedSys = messageRepository.save(sysMsg);

        ConversationDto dto = toDto(conversation);
        MessageDto sysDto = MessageDto.from(savedSys);

        notificationService.sendConversationEventToUser(conversation.getCustomer().getUsername(), "CLOSED", dto);
        notificationService.sendMessageToUser(conversation.getCustomer().getUsername(), sysDto);
        if (conversation.getAgent() != null) {
            notificationService.sendConversationEventToUser(conversation.getAgent().getUsername(), "CLOSED", dto);
            notificationService.sendMessageToUser(conversation.getAgent().getUsername(), sysDto);
        }
        // Only broadcast CLOSED to the shared agent queue if this conversation was still WAITING
        // (prevents leaking Agent A's closed conversation metadata to Agent B).
        if (wasWaiting) {
            notificationService.broadcastAgentQueueEvent("CLOSED", dto);
        }

        log.info("Conversation #{} closed by {}", conversationId, actor.getUsername());
        return dto;
    }

    @Transactional(readOnly = true)
    public Conversation loadWithParticipants(Long conversationId) {
        return conversationRepository.findByIdWithParticipants(conversationId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy cuộc hội thoại #" + conversationId));
    }

    public void assertCanViewConversation(Conversation c, User user) {
        if (user.hasRole(RoleName.ROLE_ADMIN)) {
            return;
        }
        if (user.hasRole(RoleName.ROLE_CUSTOMER)) {
            if (!c.getCustomer().getId().equals(user.getId())) {
                throw new ForbiddenOperationException("Bạn không có quyền truy cập cuộc hội thoại này.");
            }
            return;
        }
        if (user.hasRole(RoleName.ROLE_AGENT)) {
            boolean isAssigned = c.getAgent() != null && c.getAgent().getId().equals(user.getId());
            boolean isWaiting = c.getStatus() == ConversationStatus.WAITING;
            if (!isAssigned && !isWaiting) {
                throw new ForbiddenOperationException("Cuộc hội thoại này thuộc về nhân viên khác.");
            }
            return;
        }
        throw new ForbiddenOperationException("Không có quyền truy cập.");
    }

    public void assertCanAccessPrivateMessages(Conversation c, User user) {
        if (user.hasRole(RoleName.ROLE_ADMIN)) {
            return;
        }
        if (user.hasRole(RoleName.ROLE_CUSTOMER)) {
            if (!c.getCustomer().getId().equals(user.getId())) {
                throw new ForbiddenOperationException("Bạn không có quyền xem tin nhắn của cuộc hội thoại này.");
            }
            return;
        }
        if (user.hasRole(RoleName.ROLE_AGENT)) {
            boolean isAssigned = c.getAgent() != null && c.getAgent().getId().equals(user.getId());
            boolean isWaitingPreview = c.getStatus() == ConversationStatus.WAITING && c.getAgent() == null;
            if (!isAssigned && !isWaitingPreview) {
                throw new ForbiddenOperationException("Bạn không được phân công cuộc hội thoại này.");
            }
            return;
        }
        throw new ForbiddenOperationException("Không có quyền truy cập.");
    }

    public void assertCanSendMessage(Conversation c, User user) {
        if (!user.isActive()) {
            throw new ForbiddenOperationException("Tài khoản của bạn đã bị khóa.");
        }
        if (c.getStatus() == ConversationStatus.CLOSED) {
            throw new BadRequestException("Không thể gửi tin nhắn vào cuộc hội thoại đã kết thúc.");
        }
        if (user.hasRole(RoleName.ROLE_CUSTOMER)) {
            if (!c.getCustomer().getId().equals(user.getId())) {
                throw new ForbiddenOperationException("Bạn không có quyền gửi tin nhắn vào cuộc hội thoại này.");
            }
            return;
        }
        if (user.hasRole(RoleName.ROLE_AGENT) || user.hasRole(RoleName.ROLE_ADMIN)) {
            if (c.getAgent() == null) {
                throw new BadRequestException("Vui lòng nhấn 'Nhận hỗ trợ' trước khi trả lời khách hàng.");
            }
            if (!user.hasRole(RoleName.ROLE_ADMIN) && !c.getAgent().getId().equals(user.getId())) {
                throw new ForbiddenOperationException("Cuộc hội thoại này đang do nhân viên khác phụ trách.");
            }
            return;
        }
        throw new ForbiddenOperationException("Không có quyền gửi tin nhắn.");
    }

    private void assertCanCloseConversation(Conversation c, User actor) {
        if (actor.hasRole(RoleName.ROLE_ADMIN)) {
            return;
        }
        if (actor.hasRole(RoleName.ROLE_CUSTOMER) && c.getCustomer().getId().equals(actor.getId())) {
            return;
        }
        if (actor.hasRole(RoleName.ROLE_AGENT) && c.getAgent() != null && c.getAgent().getId().equals(actor.getId())) {
            return;
        }
        throw new ForbiddenOperationException("Bạn không có quyền kết thúc cuộc hội thoại này.");
    }

    public ConversationDto toDto(Conversation c) {
        boolean customerOnline = presenceService.isOnline(c.getCustomer().getUsername());
        boolean agentOnline = c.getAgent() != null && presenceService.isOnline(c.getAgent().getUsername());
        RatingDto ratingDto = ratingRepository.findByConversationId(c.getId()).map(RatingDto::from).orElse(null);
        return ConversationDto.from(c, customerOnline, agentOnline, ratingDto);
    }

    public ConversationDto toDtoForViewer(Conversation c, User viewer) {
        boolean isUnassignedAgentPreview = viewer != null
                && viewer.hasRole(RoleName.ROLE_AGENT)
                && !viewer.hasRole(RoleName.ROLE_ADMIN)
                && c.getStatus() == ConversationStatus.WAITING
                && c.getAgent() == null;
        if (isUnassignedAgentPreview) {
            User cu = c.getCustomer();
            boolean customerOnline = presenceService.isOnline(cu.getUsername());
            UserSummaryDto masked = new UserSummaryDto(
                    cu.getId(), cu.getUsername(), "", cu.getFullName(), cu.getAvatarColor(), null,
                    cu.getPrimaryRole(), customerOnline, cu.isActive(), cu.getLastSeenAt()
            );
            return new ConversationDto(
                    c.getId(), masked, null, c.getSubject(), c.getOrderCode(), c.getStatus(),
                    "Khách hàng đang chờ hỗ trợ (" + c.getUnreadAgentCount() + " tin nhắn)",
                    c.getLastMessageAt(), 0, c.getUnreadAgentCount(),
                    c.getCreatedAt(), c.getAcceptedAt(), c.getClosedAt(), null, null
            );
        }
        return toDto(c);
    }

    private boolean matchesSearch(Conversation c, String q) {
        return c.getSubject().toLowerCase().contains(q)
                || (c.getOrderCode() != null && c.getOrderCode().toLowerCase().contains(q))
                || c.getCustomer().getFullName().toLowerCase().contains(q)
                || c.getCustomer().getUsername().toLowerCase().contains(q)
                || (c.getLastMessagePreview() != null && c.getLastMessagePreview().toLowerCase().contains(q));
    }

    public static String truncatePreview(String text) {
        if (text == null) return "";
        String cleaned = text.replaceAll("\\s+", " ").trim();
        return cleaned.length() > 140 ? cleaned.substring(0, 140) + "…" : cleaned;
    }
}
