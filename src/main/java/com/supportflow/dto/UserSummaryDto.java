package com.supportflow.dto;

import com.supportflow.entity.User;

import java.time.Instant;

public record UserSummaryDto(
        Long id,
        String username,
        String email,
        String fullName,
        String avatarColor,
        String phone,
        String role,
        boolean online,
        boolean active,
        Instant lastSeenAt
) {
    public static UserSummaryDto from(User user, boolean online) {
        if (user == null) return null;
        return new UserSummaryDto(
                user.getId(),
                user.getUsername(),
                user.getEmail(),
                user.getFullName(),
                user.getAvatarColor(),
                user.getPhone(),
                user.getPrimaryRole(),
                online,
                user.isActive(),
                user.getLastSeenAt()
        );
    }
}
