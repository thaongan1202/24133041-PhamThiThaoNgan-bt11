package com.supportflow.service;

import com.supportflow.dto.DashboardStatsDto;
import com.supportflow.entity.Conversation;
import com.supportflow.entity.ConversationStatus;
import com.supportflow.entity.RoleName;
import com.supportflow.repository.ConversationRepository;
import com.supportflow.repository.MessageRepository;
import com.supportflow.repository.RatingRepository;
import com.supportflow.repository.UserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.util.List;

@Service
public class AnalyticsService {

    private final ConversationRepository conversationRepository;
    private final MessageRepository messageRepository;
    private final UserRepository userRepository;
    private final RatingRepository ratingRepository;
    private final PresenceService presenceService;

    public AnalyticsService(ConversationRepository conversationRepository,
                            MessageRepository messageRepository,
                            UserRepository userRepository,
                            RatingRepository ratingRepository,
                            PresenceService presenceService) {
        this.conversationRepository = conversationRepository;
        this.messageRepository = messageRepository;
        this.userRepository = userRepository;
        this.ratingRepository = ratingRepository;
        this.presenceService = presenceService;
    }

    @Transactional(readOnly = true)
    public DashboardStatsDto getStats() {
        long totalConversations = conversationRepository.count();
        long waiting = conversationRepository.countByStatus(ConversationStatus.WAITING);
        long active = conversationRepository.countByStatus(ConversationStatus.ACTIVE);
        long closed = conversationRepository.countByStatus(ConversationStatus.CLOSED);
        long totalMessages = messageRepository.count();
        long totalAgents = userRepository.findAllByRole(RoleName.ROLE_AGENT).size();
        int onlineAgents = presenceService.getOnlineAgentCount();

        List<Conversation> replied = conversationRepository.findAllWithFirstReply();
        double avgSeconds = 0.0;
        if (!replied.isEmpty()) {
            long sumSeconds = 0;
            int valid = 0;
            for (Conversation c : replied) {
                long sec = Duration.between(c.getAcceptedAt(), c.getFirstAgentReplyAt()).getSeconds();
                if (sec >= 0) {
                    sumSeconds += sec;
                    valid++;
                }
            }
            if (valid > 0) {
                avgSeconds = Math.round((sumSeconds * 10.0) / valid) / 10.0;
            }
        }

        Double avgRatingObj = ratingRepository.findAverageScore();
        double avgRating = avgRatingObj == null ? 0.0 : Math.round(avgRatingObj * 10.0) / 10.0;

        return new DashboardStatsDto(
                totalConversations,
                waiting,
                active,
                closed,
                totalMessages,
                totalAgents,
                onlineAgents,
                avgSeconds,
                avgRating
        );
    }
}
