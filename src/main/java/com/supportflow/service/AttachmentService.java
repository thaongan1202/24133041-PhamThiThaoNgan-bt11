package com.supportflow.service;

import com.supportflow.config.AppProperties;
import com.supportflow.dto.MessageDto;
import com.supportflow.entity.Attachment;
import com.supportflow.entity.Conversation;
import com.supportflow.entity.User;
import com.supportflow.exception.BadRequestException;
import com.supportflow.exception.ResourceNotFoundException;
import com.supportflow.repository.AttachmentRepository;
import org.springframework.core.io.Resource;
import org.springframework.core.io.UrlResource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.net.MalformedURLException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.util.Map;
import java.util.UUID;

@Service
public class AttachmentService {

    private static final Map<String, String> EXT_MAP = Map.of(
            "image/jpeg", ".jpg",
            "image/png", ".png",
            "image/webp", ".webp",
            "image/gif", ".gif"
    );

    private final AppProperties appProperties;
    private final MessageService messageService;
    private final AttachmentRepository attachmentRepository;
    private final ConversationService conversationService;
    private final UserService userService;

    public AttachmentService(AppProperties appProperties,
                             MessageService messageService,
                             AttachmentRepository attachmentRepository,
                             ConversationService conversationService,
                             UserService userService) {
        this.appProperties = appProperties;
        this.messageService = messageService;
        this.attachmentRepository = attachmentRepository;
        this.conversationService = conversationService;
        this.userService = userService;
    }

    @Transactional
    public MessageDto uploadImageAndSendMessage(String authenticatedUsername,
                                                Long conversationId,
                                                MultipartFile file,
                                                String caption,
                                                String clientMessageId) {
        if (file == null || file.isEmpty()) {
            throw new BadRequestException("Vui lòng chọn tệp hình ảnh.");
        }
        if (file.getSize() > appProperties.getUpload().getMaxSizeBytes()) {
            throw new BadRequestException("Kích thước hình ảnh vượt quá giới hạn 5MB.");
        }

        // Verify permission and conversation state BEFORE writing anything to disk
        User sender = userService.getByUsername(authenticatedUsername);
        Conversation conversation = conversationService.loadWithParticipants(conversationId);
        conversationService.assertCanSendMessage(conversation, sender);

        String declaredContentType = file.getContentType();
        if (declaredContentType == null || !appProperties.getUpload().getAllowedContentTypes().contains(declaredContentType.toLowerCase())) {
            throw new BadRequestException("Chỉ chấp nhận tệp hình ảnh (JPG, PNG, WEBP, GIF).");
        }

        byte[] bytes;
        try {
            bytes = file.getBytes();
        } catch (IOException ex) {
            throw new BadRequestException("Không thể đọc nội dung tệp tải lên.");
        }

        // Verify magic bytes match a real image format (prevents spoofed Content-Type uploads)
        String detectedType = detectImageMimeType(bytes);
        if (detectedType == null) {
            throw new BadRequestException("Nội dung tệp không phải hình ảnh hợp lệ (JPG, PNG, WEBP, GIF).");
        }

        String ext = EXT_MAP.get(detectedType);
        String storedFilename = UUID.randomUUID() + ext;
        String originalFilename = sanitizeFilename(file.getOriginalFilename());

        Path uploadRoot = Paths.get(appProperties.getUpload().getDir()).toAbsolutePath().normalize();
        Path targetPath = uploadRoot.resolve(storedFilename).normalize();
        if (!targetPath.startsWith(uploadRoot)) {
            throw new BadRequestException("Tên tệp không hợp lệ.");
        }

        try {
            Files.createDirectories(uploadRoot);
            Files.copy(new ByteArrayInputStream(bytes), targetPath, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException ex) {
            throw new BadRequestException("Không thể lưu tệp hình ảnh.");
        }

        try {
            return messageService.saveImageMessage(
                    authenticatedUsername,
                    conversationId,
                    caption,
                    clientMessageId,
                    originalFilename,
                    storedFilename,
                    detectedType,
                    bytes.length
            );
        } catch (RuntimeException ex) {
            try {
                Files.deleteIfExists(targetPath);
            } catch (IOException ignored) {
            }
            throw ex;
        }
    }

    @Transactional(readOnly = true)
    public LoadedAttachment loadForAuthorizedUser(String storedFilename, String username) {
        if (storedFilename == null || storedFilename.contains("..") || storedFilename.contains("/") || storedFilename.contains("\\")) {
            throw new BadRequestException("Đường dẫn tệp không hợp lệ.");
        }

        Attachment attachment = attachmentRepository.findByStoredFilename(storedFilename)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy tệp đính kèm."));

        User user = userService.getByUsername(username);
        conversationService.assertCanAccessPrivateMessages(attachment.getMessage().getConversation(), user);

        Path uploadRoot = Paths.get(appProperties.getUpload().getDir()).toAbsolutePath().normalize();
        Path filePath = uploadRoot.resolve(attachment.getStoredFilename()).normalize();
        if (!filePath.startsWith(uploadRoot) || !Files.exists(filePath)) {
            throw new ResourceNotFoundException("Tệp hình ảnh không tồn tại trên máy chủ.");
        }

        try {
            Resource resource = new UrlResource(filePath.toUri());
            return new LoadedAttachment(resource, attachment.getContentType(), attachment.getOriginalFilename());
        } catch (MalformedURLException ex) {
            throw new ResourceNotFoundException("Không thể đọc tệp hình ảnh.");
        }
    }

    static String detectImageMimeType(byte[] data) {
        if (data == null || data.length < 12) return null;
        // JPEG: FF D8 FF
        if ((data[0] & 0xFF) == 0xFF && (data[1] & 0xFF) == 0xD8 && (data[2] & 0xFF) == 0xFF) {
            return "image/jpeg";
        }
        // PNG: 89 50 4E 47 0D 0A 1A 0A
        if ((data[0] & 0xFF) == 0x89 && data[1] == 0x50 && data[2] == 0x4E && data[3] == 0x47
                && data[4] == 0x0D && data[5] == 0x0A && data[6] == 0x1A && data[7] == 0x0A) {
            return "image/png";
        }
        // GIF: GIF87a or GIF89a
        if (data[0] == 'G' && data[1] == 'I' && data[2] == 'F' && data[3] == '8'
                && (data[4] == '7' || data[4] == '9') && data[5] == 'a') {
            return "image/gif";
        }
        // WEBP: RIFF....WEBP
        if (data[0] == 'R' && data[1] == 'I' && data[2] == 'F' && data[3] == 'F'
                && data[8] == 'W' && data[9] == 'E' && data[10] == 'B' && data[11] == 'P') {
            return "image/webp";
        }
        return null;
    }

    private String sanitizeFilename(String name) {
        if (name == null || name.isBlank()) return "image";
        String base = Paths.get(name).getFileName().toString();
        return base.replaceAll("[^a-zA-Z0-9._\\-\\s]", "_");
    }

    public record LoadedAttachment(Resource resource, String contentType, String originalFilename) {}
}
