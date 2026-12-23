package com.supportflow.service;

import com.supportflow.dto.RatingDto;
import com.supportflow.dto.RatingRequest;
import com.supportflow.entity.Conversation;
import com.supportflow.entity.ConversationStatus;
import com.supportflow.entity.Rating;
import com.supportflow.entity.User;
import com.supportflow.exception.BadRequestException;
import com.supportflow.exception.ConflictException;
import com.supportflow.exception.ForbiddenOperationException;
import com.supportflow.repository.RatingRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class RatingService {

    private final RatingRepository ratingRepository;
    private final ConversationService conversationService;
    private final UserService userService;

    public RatingService(RatingRepository ratingRepository,
                         ConversationService conversationService,
                         UserService userService) {
        this.ratingRepository = ratingRepository;
        this.conversationService = conversationService;
        this.userService = userService;
    }

    @Transactional
    public RatingDto submitRating(Long conversationId, String customerUsername, RatingRequest req) {
        User customer = userService.getByUsername(customerUsername);
        Conversation conversation = conversationService.loadWithParticipants(conversationId);

        if (!conversation.getCustomer().getId().equals(customer.getId())) {
            throw new ForbiddenOperationException("Bạn chỉ có thể đánh giá cuộc hội thoại của chính mình.");
        }
        if (conversation.getStatus() != ConversationStatus.CLOSED) {
            throw new BadRequestException("Chỉ có thể đánh giá sau khi cuộc hội thoại đã kết thúc.");
        }
        if (ratingRepository.findByConversationId(conversationId).isPresent()) {
            throw new ConflictException("Bạn đã đánh giá cuộc hội thoại này rồi.");
        }

        Rating rating = new Rating();
        rating.setConversation(conversation);
        rating.setCustomer(customer);
        rating.setAgent(conversation.getAgent());
        rating.setScore(req.score());
        rating.setComment(req.comment() != null ? req.comment().trim() : null);

        Rating saved = ratingRepository.save(rating);
        return RatingDto.from(saved);
    }
}
