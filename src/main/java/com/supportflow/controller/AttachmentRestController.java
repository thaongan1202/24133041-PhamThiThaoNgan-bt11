package com.supportflow.controller;

import com.supportflow.dto.MessageDto;
import com.supportflow.service.AttachmentService;
import org.springframework.core.io.Resource;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.concurrent.TimeUnit;

@RestController
@RequestMapping("/api")
public class AttachmentRestController {

    private final AttachmentService attachmentService;

    public AttachmentRestController(AttachmentService attachmentService) {
        this.attachmentService = attachmentService;
    }

    @PostMapping(value = "/conversations/{conversationId}/attachments", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<MessageDto> upload(@PathVariable Long conversationId,
                                             @RequestParam("file") MultipartFile file,
                                             @RequestParam(value = "caption", required = false) String caption,
                                             @RequestParam(value = "clientMessageId", required = false) String clientMessageId,
                                             @AuthenticationPrincipal UserDetails user) {
        MessageDto dto = attachmentService.uploadImageAndSendMessage(
                user.getUsername(), conversationId, file, caption, clientMessageId);
        return ResponseEntity.status(HttpStatus.CREATED).body(dto);
    }

    @GetMapping("/attachments/{storedFilename}")
    public ResponseEntity<Resource> getAttachment(@PathVariable String storedFilename,
                                                  @AuthenticationPrincipal UserDetails user) {
        AttachmentService.LoadedAttachment loaded = attachmentService.loadForAuthorizedUser(storedFilename, user.getUsername());
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(loaded.contentType()))
                .cacheControl(CacheControl.maxAge(1, TimeUnit.HOURS).cachePrivate())
                .body(loaded.resource());
    }
}
