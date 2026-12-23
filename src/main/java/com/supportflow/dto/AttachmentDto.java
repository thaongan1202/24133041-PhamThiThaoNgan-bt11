package com.supportflow.dto;

import com.supportflow.entity.Attachment;

public record AttachmentDto(
        Long id,
        String originalFilename,
        String url,
        String contentType,
        long fileSize
) {
    public static AttachmentDto from(Attachment a) {
        if (a == null) return null;
        return new AttachmentDto(
                a.getId(),
                a.getOriginalFilename(),
                "/api/attachments/" + a.getStoredFilename(),
                a.getContentType(),
                a.getFileSize()
        );
    }
}
