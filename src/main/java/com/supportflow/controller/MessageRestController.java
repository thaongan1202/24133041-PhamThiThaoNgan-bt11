package com.supportflow.controller;

import com.supportflow.dto.MessageDto;
import com.supportflow.dto.MessagePageDto;
import com.supportflow.dto.ReadReceiptEvent;
import com.supportflow.service.MessageService;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/conversations/{conversationId}/messages")
public class MessageRestController {

    private final MessageService messageService;

    public MessageRestController(MessageService messageService) {
        this.messageService = messageService;
    }

    @GetMapping
    public MessagePageDto list(@PathVariable Long conversationId,
                               @AuthenticationPrincipal UserDetails user,
                               @RequestParam(defaultValue = "0") int page,
                               @RequestParam(defaultValue = "30") int size) {
        return messageService.getPagedMessages(conversationId, user.getUsername(), page, size);
    }

    @GetMapping("/missed")
    public List<MessageDto> missed(@PathVariable Long conversationId,
                                   @RequestParam(defaultValue = "0") Long afterId,
                                   @AuthenticationPrincipal UserDetails user) {
        return messageService.getMissedMessages(conversationId, afterId, user.getUsername());
    }

    @PostMapping("/read")
    public ReadReceiptEvent markRead(@PathVariable Long conversationId,
                                     @AuthenticationPrincipal UserDetails user) {
        return messageService.markAsRead(conversationId, user.getUsername());
    }
}
