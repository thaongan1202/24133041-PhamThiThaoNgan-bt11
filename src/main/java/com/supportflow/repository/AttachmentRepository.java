package com.supportflow.repository;

import com.supportflow.entity.Attachment;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface AttachmentRepository extends JpaRepository<Attachment, Long> {
    @EntityGraph(attributePaths = {"message", "message.conversation", "message.conversation.customer", "message.conversation.agent"})
    Optional<Attachment> findByStoredFilename(String storedFilename);
}
