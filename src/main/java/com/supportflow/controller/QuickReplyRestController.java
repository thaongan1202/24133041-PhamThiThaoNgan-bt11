package com.supportflow.controller;

import com.supportflow.dto.QuickReplyDto;
import com.supportflow.service.QuickReplyService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/quick-replies")
public class QuickReplyRestController {

    private final QuickReplyService quickReplyService;

    public QuickReplyRestController(QuickReplyService quickReplyService) {
        this.quickReplyService = quickReplyService;
    }

    @GetMapping
    public List<QuickReplyDto> list() {
        return quickReplyService.listActive();
    }
}
