package com.supportflow.service;

import com.supportflow.dto.QuickReplyDto;
import com.supportflow.entity.QuickReply;
import com.supportflow.repository.QuickReplyRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class QuickReplyService {

    private final QuickReplyRepository quickReplyRepository;

    public QuickReplyService(QuickReplyRepository quickReplyRepository) {
        this.quickReplyRepository = quickReplyRepository;
    }

    @Transactional(readOnly = true)
    public List<QuickReplyDto> listActive() {
        return quickReplyRepository.findAllByActiveTrueOrderByCategoryAscTitleAsc().stream()
                .map(QuickReplyDto::from)
                .toList();
    }
}
