package com.supportflow.dto;

import com.supportflow.entity.Rating;

import java.time.Instant;

public record RatingDto(
        Long id,
        Long conversationId,
        int score,
        String comment,
        Instant createdAt
) {
    public static RatingDto from(Rating r) {
        if (r == null) return null;
        return new RatingDto(r.getId(), r.getConversation().getId(), r.getScore(), r.getComment(), r.getCreatedAt());
    }
}
