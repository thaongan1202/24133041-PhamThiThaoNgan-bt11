package com.supportflow.controller;

import com.supportflow.dto.*;
import com.supportflow.service.ConversationService;
import com.supportflow.service.MessageService;
import com.supportflow.service.RatingService;
import jakarta.validation.Valid;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.*;

import java.nio.charset.StandardCharsets;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;

@RestController
@RequestMapping("/api/conversations")
public class ConversationRestController {

    private static final DateTimeFormatter VN_TIME = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm:ss")
            .withZone(ZoneId.of("Asia/Ho_Chi_Minh"));

    private final ConversationService conversationService;
    private final MessageService messageService;
    private final RatingService ratingService;

    public ConversationRestController(ConversationService conversationService,
                                      MessageService messageService,
                                      RatingService ratingService) {
        this.conversationService = conversationService;
        this.messageService = messageService;
        this.ratingService = ratingService;
    }

    @GetMapping
    public List<ConversationDto> list(@AuthenticationPrincipal UserDetails user,
                                      @RequestParam(required = false) String status,
                                      @RequestParam(required = false) String search) {
        return conversationService.listForUser(user.getUsername(), status, search);
    }

    @PostMapping
    public ResponseEntity<ConversationDto> create(@AuthenticationPrincipal UserDetails user,
                                                  @Valid @RequestBody CreateConversationRequest request) {
        ConversationDto created = conversationService.createConversation(user.getUsername(), request);
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    @GetMapping("/{id}")
    public ConversationDto detail(@PathVariable Long id,
                                  @AuthenticationPrincipal UserDetails user) {
        return conversationService.getDetail(id, user.getUsername());
    }

    @PostMapping("/{id}/accept")
    public ConversationDto accept(@PathVariable Long id,
                                  @AuthenticationPrincipal UserDetails user) {
        return conversationService.acceptConversation(id, user.getUsername());
    }

    @PostMapping("/{id}/close")
    public ConversationDto close(@PathVariable Long id,
                                 @AuthenticationPrincipal UserDetails user) {
        return conversationService.closeConversation(id, user.getUsername());
    }

    @PostMapping("/{id}/rating")
    public ResponseEntity<RatingDto> rate(@PathVariable Long id,
                                          @AuthenticationPrincipal UserDetails user,
                                          @Valid @RequestBody RatingRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ratingService.submitRating(id, user.getUsername(), request));
    }

    @GetMapping("/{id}/export")
    public ResponseEntity<byte[]> exportTranscript(@PathVariable Long id,
                                                   @AuthenticationPrincipal UserDetails user) {
        ConversationDto conv = conversationService.getDetail(id, user.getUsername());
        List<MessageDto> messages = messageService.getAllForExport(id, user.getUsername());

        StringBuilder sb = new StringBuilder();
        sb.append("SUPPORTFLOW - LỊCH SỬ HỘI THOẠI #").append(conv.id()).append("\n");
        sb.append("Chủ đề: ").append(conv.subject()).append("\n");
        if (conv.orderCode() != null) {
            sb.append("Mã đơn hàng: ").append(conv.orderCode()).append("\n");
        }
        sb.append("Khách hàng: ").append(conv.customer().fullName()).append("\n");
        sb.append("Nhân viên: ").append(conv.agent() != null ? conv.agent().fullName() : "Chưa phân công").append("\n");
        sb.append("Trạng thái: ").append(conv.status()).append("\n");
        sb.append("--------------------------------------------------\n\n");

        for (MessageDto m : messages) {
            sb.append("[").append(VN_TIME.format(m.createdAt())).append("] ")
                    .append(m.senderFullName()).append(": ")
                    .append(m.content()).append("\n");
        }

        byte[] bytes = sb.toString().getBytes(StandardCharsets.UTF_8);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"supportflow-conversation-" + id + ".txt\"")
                .contentType(new MediaType("text", "plain", StandardCharsets.UTF_8))
                .body(bytes);
    }
}
