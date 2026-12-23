package com.supportflow.dto;

import com.supportflow.entity.QuickReply;

public record QuickReplyDto(
        Long id,
        String shortcut,
        String title,
        String content,
        String category,
        boolean active
) {
    public static QuickReplyDto from(QuickReply q) {
        return new QuickReplyDto(q.getId(), q.getShortcut(), q.getTitle(), q.getContent(), q.getCategory(), q.isActive());
    }
}
