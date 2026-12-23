package com.supportflow;

import com.supportflow.dto.*;
import com.supportflow.entity.ConversationStatus;
import com.supportflow.entity.MessageStatus;
import com.supportflow.exception.BadRequestException;
import com.supportflow.exception.ConflictException;
import com.supportflow.exception.ForbiddenOperationException;
import com.supportflow.service.ConversationService;
import com.supportflow.service.MessageService;
import com.supportflow.service.UserService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import java.util.UUID;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@ActiveProfiles("test")
class SupportFlowIntegrationTest {

    @Autowired
    private ConversationService conversationService;

    @Autowired
    private MessageService messageService;

    @Autowired
    private UserService userService;

    @Test
    void fullConversationLifecycleIsolationIdempotencyAndReadReceipts() {
        // Customer 1 creates conversation
        ConversationDto created = conversationService.createConversation("customer1",
                new CreateConversationRequest("Kiểm tra đơn #DH9999", "#DH9999", "Xin chào shop 😊", "init-" + UUID.randomUUID()));
        assertEquals(ConversationStatus.WAITING, created.status());

        // Customer 2 must NOT view or send into Customer 1's conversation (TC09)
        assertThrows(ForbiddenOperationException.class,
                () -> conversationService.getDetail(created.id(), "customer2"));
        assertThrows(ForbiddenOperationException.class,
                () -> messageService.sendTextMessage("customer2",
                        new SendMessageRequest(created.id(), "Xen vào", UUID.randomUUID().toString())));

        // Agent 1 accepts
        ConversationDto accepted = conversationService.acceptConversation(created.id(), "agent1");
        assertEquals(ConversationStatus.ACTIVE, accepted.status());
        assertEquals("agent1", accepted.agent().username());

        // Vietnamese + Emoji message + idempotency (TC15, TC21)
        String clientMsgId = "dup-" + UUID.randomUUID();
        MessageDto m1 = messageService.sendTextMessage("customer1",
                new SendMessageRequest(created.id(), "Cho mình hỏi tiếng Việt có dấu 🎉", clientMsgId));
        MessageDto m1Retry = messageService.sendTextMessage("customer1",
                new SendMessageRequest(created.id(), "Cho mình hỏi tiếng Việt có dấu 🎉", clientMsgId));
        assertEquals(m1.id(), m1Retry.id(), "Retry with same clientMessageId must NOT duplicate row");

        // Validation: empty & too long rejected (TC12, TC13)
        assertThrows(BadRequestException.class,
                () -> messageService.sendTextMessage("customer1",
                        new SendMessageRequest(created.id(), "   ", UUID.randomUUID().toString())));
        assertThrows(BadRequestException.class,
                () -> messageService.sendTextMessage("customer1",
                        new SendMessageRequest(created.id(), "a".repeat(2005), UUID.randomUUID().toString())));

        // Agent reads messages -> status becomes READ (TC18)
        ReadReceiptEvent receipt = messageService.markAsRead(created.id(), "agent1");
        assertTrue(receipt.updatedCount() >= 1);
        MessagePageDto page = messageService.getPagedMessages(created.id(), "customer1", 0, 30);
        MessageDto reloaded = page.messages().stream().filter(m -> m.id().equals(m1.id())).findFirst().orElseThrow();
        assertEquals(MessageStatus.READ, reloaded.status());

        // Close conversation -> sending rejected (TC19)
        ConversationDto closed = conversationService.closeConversation(created.id(), "agent1");
        assertEquals(ConversationStatus.CLOSED, closed.status());
        assertThrows(BadRequestException.class,
                () -> messageService.sendTextMessage("customer1",
                        new SendMessageRequest(created.id(), "Gửi sau khi đóng", UUID.randomUUID().toString())));
    }

    @Test
    void twoAgentsAcceptingSameConversationOnlyOneSucceeds() throws Exception {
        ConversationDto conv = conversationService.createConversation("customer2",
                new CreateConversationRequest("Test concurrency", "#DHCONC", "Cần hỗ trợ gấp", "conc-" + UUID.randomUUID()));

        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        AtomicInteger successCount = new AtomicInteger(0);
        AtomicInteger conflictCount = new AtomicInteger(0);

        Callable<Void> task1 = () -> {
            ready.countDown();
            start.await(5, TimeUnit.SECONDS);
            try {
                conversationService.acceptConversation(conv.id(), "agent1");
                successCount.incrementAndGet();
            } catch (ConflictException ex) {
                conflictCount.incrementAndGet();
            }
            return null;
        };

        Callable<Void> task2 = () -> {
            ready.countDown();
            start.await(5, TimeUnit.SECONDS);
            try {
                conversationService.acceptConversation(conv.id(), "agent2");
                successCount.incrementAndGet();
            } catch (ConflictException ex) {
                conflictCount.incrementAndGet();
            }
            return null;
        };

        Future<Void> f1 = pool.submit(task1);
        Future<Void> f2 = pool.submit(task2);
        assertTrue(ready.await(5, TimeUnit.SECONDS));
        start.countDown();
        f1.get(10, TimeUnit.SECONDS);
        f2.get(10, TimeUnit.SECONDS);
        pool.shutdownNow();

        assertEquals(1, successCount.get(), "Exactly ONE agent must win the atomic accept");
        assertEquals(1, conflictCount.get(), "The second agent must receive ConflictException");
    }

    @Test
    void selfRegistrationAlwaysAssignsCustomerRole() {
        String suffix = UUID.randomUUID().toString().substring(0, 6);
        UserSummaryDto created = userService.registerCustomer(new RegisterRequest(
                "newuser_" + suffix,
                "Người Dùng Mới",
                "new_" + suffix + "@example.com",
                "secret123",
                "0909123456"
        ));
        assertEquals("CUSTOMER", created.role());
    }
}
