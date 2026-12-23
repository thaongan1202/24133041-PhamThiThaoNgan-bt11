package com.supportflow.dto;

import java.util.List;

public record MessagePageDto(
        List<MessageDto> messages,
        int page,
        int size,
        long totalElements,
        int totalPages,
        boolean hasMore
) {}
