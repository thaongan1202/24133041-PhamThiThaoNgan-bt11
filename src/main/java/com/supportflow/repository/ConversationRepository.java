package com.supportflow.repository;

import com.supportflow.entity.Conversation;
import com.supportflow.entity.ConversationStatus;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface ConversationRepository extends JpaRepository<Conversation, Long> {

    @EntityGraph(attributePaths = {"customer", "agent", "closedBy"})
    @Query("SELECT c FROM Conversation c WHERE c.id = :id")
    Optional<Conversation> findByIdWithParticipants(@Param("id") Long id);

    @EntityGraph(attributePaths = {"customer", "agent"})
    @Query("SELECT c FROM Conversation c WHERE c.customer.id = :customerId ORDER BY c.lastMessageAt DESC, c.id DESC")
    List<Conversation> findByCustomerIdOrderByLastActivity(@Param("customerId") Long customerId);

    @EntityGraph(attributePaths = {"customer", "agent"})
    @Query("""
            SELECT c FROM Conversation c
            WHERE c.status = com.supportflow.entity.ConversationStatus.WAITING
               OR c.agent.id = :agentId
            ORDER BY
                CASE WHEN c.status = com.supportflow.entity.ConversationStatus.WAITING THEN 0
                     WHEN c.status = com.supportflow.entity.ConversationStatus.ACTIVE THEN 1
                     ELSE 2 END,
                c.lastMessageAt DESC, c.id DESC
            """)
    List<Conversation> findForAgentDashboard(@Param("agentId") Long agentId);

    @EntityGraph(attributePaths = {"customer", "agent"})
    @Query("SELECT c FROM Conversation c ORDER BY c.lastMessageAt DESC, c.id DESC")
    List<Conversation> findAllWithParticipants();

    /**
     * Atomic conditional update to prevent two agents from accepting the same WAITING conversation.
     * Returns 1 if the current agent won the race, 0 otherwise.
     */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            UPDATE Conversation c
            SET c.agent.id = :agentId,
                c.status = com.supportflow.entity.ConversationStatus.ACTIVE,
                c.acceptedAt = :acceptedAt,
                c.version = c.version + 1
            WHERE c.id = :conversationId
              AND c.status = com.supportflow.entity.ConversationStatus.WAITING
              AND c.agent IS NULL
            """)
    int atomicAcceptConversation(@Param("conversationId") Long conversationId,
                                 @Param("agentId") Long agentId,
                                 @Param("acceptedAt") Instant acceptedAt);

    /**
     * Atomic metadata update after persisting a new message.
     * Avoids Hibernate optimistic locking failures when multiple messages arrive simultaneously
     * in the same conversation (e.g. rapid sends or simultaneous customer + agent replies).
     */
    @Modifying(flushAutomatically = true)
    @Query("""
            UPDATE Conversation c
            SET c.lastMessagePreview = :preview,
                c.lastMessageAt = :msgTime,
                c.unreadAgentCount = c.unreadAgentCount + 1
            WHERE c.id = :conversationId
            """)
    int recordCustomerMessage(@Param("conversationId") Long conversationId,
                              @Param("preview") String preview,
                              @Param("msgTime") Instant msgTime);

    @Modifying(flushAutomatically = true)
    @Query("""
            UPDATE Conversation c
            SET c.lastMessagePreview = :preview,
                c.lastMessageAt = :msgTime,
                c.unreadCustomerCount = c.unreadCustomerCount + 1,
                c.firstAgentReplyAt = COALESCE(c.firstAgentReplyAt, :msgTime)
            WHERE c.id = :conversationId
            """)
    int recordAgentMessage(@Param("conversationId") Long conversationId,
                           @Param("preview") String preview,
                           @Param("msgTime") Instant msgTime);

    long countByStatus(ConversationStatus status);

    @Query("SELECT COUNT(c) FROM Conversation c WHERE c.customer.id = :customerId")
    long countByCustomerId(@Param("customerId") Long customerId);

    @Query("SELECT COUNT(c) FROM Conversation c WHERE c.agent.id = :agentId AND c.status = com.supportflow.entity.ConversationStatus.ACTIVE")
    long countActiveByAgentId(@Param("agentId") Long agentId);

    @Query("SELECT COUNT(c) FROM Conversation c WHERE c.agent.id = :agentId AND c.status = com.supportflow.entity.ConversationStatus.CLOSED")
    long countClosedByAgentId(@Param("agentId") Long agentId);

    @Query("SELECT c FROM Conversation c WHERE c.firstAgentReplyAt IS NOT NULL AND c.acceptedAt IS NOT NULL")
    List<Conversation> findAllWithFirstReply();
}
