package com.supportflow.service;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.*;

class AttachmentServiceTest {

    @Test
    void detectsValidImageSignaturesAndRejectsSpoofedContent() {
        byte[] png = new byte[]{(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 0, 0, 0, 0};
        byte[] jpeg = new byte[]{(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0, 0, 0, 0, 0, 0, 0, 0, 0};
        byte[] gif = "GIF89a123456".getBytes(StandardCharsets.US_ASCII);
        byte[] webp = "RIFF0000WEBP".getBytes(StandardCharsets.US_ASCII);
        byte[] spoofedHtml = "<script>alert(1)</script>".getBytes(StandardCharsets.UTF_8);

        assertEquals("image/png", AttachmentService.detectImageMimeType(png));
        assertEquals("image/jpeg", AttachmentService.detectImageMimeType(jpeg));
        assertEquals("image/gif", AttachmentService.detectImageMimeType(gif));
        assertEquals("image/webp", AttachmentService.detectImageMimeType(webp));
        assertNull(AttachmentService.detectImageMimeType(spoofedHtml));
        assertNull(AttachmentService.detectImageMimeType(new byte[]{1, 2, 3}));
    }
}
