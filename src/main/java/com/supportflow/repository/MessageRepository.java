package com.supportflow.repository;

import com.supportflow.entity.Message;
import com.supportflow.entity.MessageStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface MessageRepository extends JpaRepository<Message, Long> {

    @EntityGraph(attributePaths = {"sender", "attachment"})
    @Query("SELECT m FROM Message m WHERE m.conversation.id = :conversationId ORDER BY m.createdAt DESC, m.id DESC")
    Page<Message> findPageByConversationId(@Param("conversationId") Long conversationId, Pageable pageable);

    @EntityGraph(attributePaths = {"sender", "attachment"})
    @Query("SELECT m FROM Message m WHERE m.conversation.id = :conversationId AND m.id > :afterId ORDER BY m.id ASC")
    List<Message> findMissedMessages(@Param("conversationId") Long conversationId, @Param("afterId") Long afterId);

    @EntityGraph(attributePaths = {"sender", "attachment"})
    @Query("SELECT m FROM Message m WHERE m.conversation.id = :conversationId ORDER BY m.id ASC")
    List<Message> findAllByConversationIdOrderByIdAsc(@Param("conversationId") Long conversationId);

    @EntityGraph(attributePaths = {"sender", "attachment"})
    Optional<Message> findByConversationIdAndClientMessageId(Long conversationId, String clientMessageId);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            UPDATE Message m
            SET m.status = com.supportflow.entity.MessageStatus.READ,
                m.readAt = :readAt
            WHERE m.conversation.id = :conversationId
              AND m.sender.id <> :readerId
              AND m.status <> com.supportflow.entity.MessageStatus.READ
              AND m.messageType <> com.supportflow.entity.MessageType.SYSTEM
            """)
    int markUnreadMessagesAsRead(@Param("conversationId") Long conversationId,
                                 @Param("readerId") Long readerId,
                                 @Param("readAt") Instant readAt);

    long countByConversationIdAndSenderIdNotAndStatusNot(Long conversationId, Long senderId, MessageStatus status);
}
