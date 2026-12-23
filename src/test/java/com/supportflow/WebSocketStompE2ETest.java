package com.supportflow;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.supportflow.dto.CreateConversationRequest;
import com.supportflow.dto.ReadReceiptRequest;
import com.supportflow.dto.SendMessageRequest;
import com.supportflow.dto.TypingRequest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.messaging.converter.MappingJackson2MessageConverter;
import org.springframework.messaging.simp.stomp.*;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.web.socket.WebSocketHttpHeaders;
import org.springframework.web.socket.client.standard.StandardWebSocketClient;
import org.springframework.web.socket.messaging.WebSocketStompClient;

import java.lang.reflect.Type;
import java.net.CookieManager;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import java.util.concurrent.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Real end-to-end WebSocket + STOMP test over a live TCP port.
 * Uses authenticated HTTP form-login sessions and proves:
 *  - Real 101 Switching Protocols & STOMP CONNECTED
 *  - Sanitized /topic/agent.queue broadcast (no email/phone/message leak)
 *  - Real-time private delivery between customer1 and agent1
 *  - Strict isolation: customer2 does NOT receive customer1's messages
 *  - Real-time typing indicator & read receipt delivery
 *  - Unauthorized SUBSCRIBE rejection for customer1 on /topic/agent.queue
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
class WebSocketStompE2ETest {

    @LocalServerPort
    private int port;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private com.supportflow.service.UserService userService;

    @Autowired
    private com.supportflow.websocket.WebSocketSessionRegistry sessionRegistry;

    @Test
    void lockingUserAccountForceClosesActiveWebSocketSession() throws Exception {
        String suffix = UUID.randomUUID().toString().substring(0, 6);
        var created = userService.registerCustomer(new com.supportflow.dto.RegisterRequest(
                "locktest_" + suffix,
                "Lock Test User",
                "lock_" + suffix + "@example.com",
                "secret123",
                null
        ));

        AuthSession sessionAuth = login(created.username(), "secret123");
        WebSocketStompClient stompClient = createStompClient();
        CountDownLatch closedLatch = new CountDownLatch(1);

        WebSocketHttpHeaders headers = new WebSocketHttpHeaders();
        headers.add("Origin", "http://localhost:" + port);
        headers.add("Cookie", "SUPPORTFLOW_SESSION=" + sessionAuth.sessionCookie());
        StompSession ws = stompClient.connectAsync(
                "ws://127.0.0.1:" + port + "/ws",
                headers,
                new StompHeaders(),
                new StompSessionHandlerAdapter() {
                    @Override
                    public void handleTransportError(StompSession s, Throwable ex) {
                        closedLatch.countDown();
                    }
                }
        ).get(5, TimeUnit.SECONDS);

        Thread.sleep(150);
        assertEquals(1, sessionRegistry.getActiveSessionCount(created.username()));

        // Admin locks account -> active WebSocket session must be forcibly closed immediately!
        userService.toggleUserActive(created.id(), false);

        // Wait up to 3s for session registry to reach 0 and client socket to close
        long deadline = System.currentTimeMillis() + 3000;
        while (sessionRegistry.getActiveSessionCount(created.username()) > 0 && System.currentTimeMillis() < deadline) {
            Thread.sleep(50);
        }
        assertEquals(0, sessionRegistry.getActiveSessionCount(created.username()),
                "Locking account must force-close active WebSocket sessions");
        assertTrue(!ws.isConnected() || closedLatch.await(1, TimeUnit.SECONDS),
                "Client STOMP session must close after account lock");
        stompClient.stop();
    }

    @Test
    void concurrentMultipleCustomersAndAgentNoLostOrCrossedMessages() throws Exception {
        AuthSession agent = login("agent1", "agent123");
        int numCustomers = 5;
        int msgsPerCustomer = 4;

        WebSocketStompClient stompClient = createStompClient();
        StompSession agentWs = connect(stompClient, agent.sessionCookie());
        BlockingQueue<JsonNode> agentIncoming = new LinkedBlockingQueue<>();
        subscribeJson(agentWs, "/user/queue/messages", agentIncoming);

        java.util.List<AuthSession> customers = new java.util.ArrayList<>();
        java.util.List<StompSession> customerSessions = new java.util.ArrayList<>();
        java.util.Map<Long, String> convToOwner = new ConcurrentHashMap<>();
        java.util.Map<String, BlockingQueue<JsonNode>> customerInbox = new ConcurrentHashMap<>();

        try {
            for (int i = 0; i < numCustomers; i++) {
                String suffix = i + "_" + UUID.randomUUID().toString().substring(0, 5);
                userService.registerCustomer(new com.supportflow.dto.RegisterRequest(
                        "loadc_" + suffix, "Load Customer " + i, "loadc_" + suffix + "@example.com", "secret123", null));
                AuthSession auth = login("loadc_" + suffix, "secret123");
                StompSession cWs = connect(stompClient, auth.sessionCookie());
                BlockingQueue<JsonNode> inbox = new LinkedBlockingQueue<>();
                subscribeJson(cWs, "/user/queue/messages", inbox);

                customers.add(auth);
                customerSessions.add(cWs);
                customerInbox.put("loadc_" + suffix, inbox);

                HttpResponse<String> created = postJson(auth, "/api/conversations",
                        new CreateConversationRequest("Load test " + i, "#LOAD" + i, "Hello " + i, "init-" + UUID.randomUUID()));
                assertEquals(201, created.statusCode());
                long convId = objectMapper.readTree(created.body()).get("id").asLong();
                convToOwner.put(convId, "loadc_" + suffix);

                HttpResponse<String> accepted = postJson(agent, "/api/conversations/" + convId + "/accept", null);
                assertEquals(200, accepted.statusCode());
            }

            Thread.sleep(250);

            // Fire all customer messages concurrently
            ExecutorService pool = Executors.newFixedThreadPool(numCustomers);
            CountDownLatch start = new CountDownLatch(1);
            java.util.List<Future<?>> futures = new java.util.ArrayList<>();
            java.util.Set<String> expectedTokens = ConcurrentHashMap.newKeySet();

            int idx = 0;
            for (var entry : convToOwner.entrySet()) {
                long convId = entry.getKey();
                StompSession cWs = customerSessions.get(idx++);
                futures.add(pool.submit(() -> {
                    try {
                        start.await(5, TimeUnit.SECONDS);
                        for (int m = 0; m < msgsPerCustomer; m++) {
                            String token = "LOAD-C" + convId + "-M" + m + "-" + UUID.randomUUID().toString().substring(0, 6);
                            expectedTokens.add(token);
                            cWs.send("/app/chat.send", new SendMessageRequest(convId, token, UUID.randomUUID().toString()));
                        }
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                    }
                }));
            }
            start.countDown();
            for (Future<?> f : futures) {
                f.get(10, TimeUnit.SECONDS);
            }
            pool.shutdownNow();

            // Verify agent receives EVERY SINGLE unique message with zero loss
            java.util.Set<String> receivedByAgent = ConcurrentHashMap.newKeySet();
            long deadline = System.currentTimeMillis() + 10_000;
            while (receivedByAgent.size() < expectedTokens.size() && System.currentTimeMillis() < deadline) {
                JsonNode node = agentIncoming.poll(200, TimeUnit.MILLISECONDS);
                if (node != null) {
                    String text = node.path("content").asText();
                    if (expectedTokens.contains(text)) {
                        receivedByAgent.add(text);
                    }
                }
            }
            assertEquals(expectedTokens.size(), receivedByAgent.size(),
                    "Agent must receive 100% of concurrent messages from 5 simultaneous customers");

            // Verify strict isolation: no customer ever received another customer's LOAD token
            for (var inboxEntry : customerInbox.entrySet()) {
                String owner = inboxEntry.getKey();
                BlockingQueue<JsonNode> inbox = inboxEntry.getValue();
                JsonNode msg;
                while ((msg = inbox.poll()) != null) {
                    String text = msg.path("content").asText();
                    if (text.startsWith("LOAD-C")) {
                        assertEquals(owner, msg.path("senderUsername").asText(),
                                "Customer " + owner + " MUST NOT receive message belonging to another customer!");
                    }
                }
            }
        } finally {
            customerSessions.forEach(s -> { if (s.isConnected()) s.disconnect(); });
            if (agentWs.isConnected()) agentWs.disconnect();
            stompClient.stop();
        }
    }

    private record AuthSession(String sessionCookie, String xsrfToken, HttpClient client) {}

    @Test
    void fullRealTimeStompFlowWithPrivacyAndIsolation() throws Exception {
        AuthSession customer1 = login("customer1", "customer123");
        AuthSession customer2 = login("customer2", "customer123");
        AuthSession agent1 = login("agent1", "agent123");

        WebSocketStompClient stompClient = createStompClient();

        StompSession c1Session = connect(stompClient, customer1.sessionCookie());
        StompSession c2Session = connect(stompClient, customer2.sessionCookie());
        StompSession a1Session = connect(stompClient, agent1.sessionCookie());

        try {
            BlockingQueue<JsonNode> agentQueueEvents = new LinkedBlockingQueue<>();
            BlockingQueue<JsonNode> agentMessages = new LinkedBlockingQueue<>();
            BlockingQueue<JsonNode> c1Messages = new LinkedBlockingQueue<>();
            BlockingQueue<JsonNode> c1Typing = new LinkedBlockingQueue<>();
            BlockingQueue<JsonNode> c1Receipts = new LinkedBlockingQueue<>();
            BlockingQueue<JsonNode> c2Messages = new LinkedBlockingQueue<>();
            BlockingQueue<JsonNode> c1ConvEvents = new LinkedBlockingQueue<>();

            subscribeJson(a1Session, "/topic/agent.queue", agentQueueEvents);
            subscribeJson(a1Session, "/user/queue/messages", agentMessages);
            subscribeJson(c1Session, "/user/queue/messages", c1Messages);
            subscribeJson(c1Session, "/user/queue/typing", c1Typing);
            subscribeJson(c1Session, "/user/queue/receipts", c1Receipts);
            subscribeJson(c1Session, "/user/queue/conversations", c1ConvEvents);
            subscribeJson(c2Session, "/user/queue/messages", c2Messages);

            // Brief pause so broker registers all subscriptions
            Thread.sleep(250);

            // 1. Customer1 creates a conversation with secret message & private order
            String secretFirstMsg = "Bí mật đơn hàng riêng của Lan " + UUID.randomUUID();
            CreateConversationRequest createReq = new CreateConversationRequest(
                    "E2E WebSocket Test", "#DHE2E", secretFirstMsg, "init-" + UUID.randomUUID());
            HttpResponse<String> createResp = postJson(customer1, "/api/conversations", createReq);
            assertEquals(201, createResp.statusCode());
            long convId = objectMapper.readTree(createResp.body()).get("id").asLong();

            // Agent1 receives CREATED on /topic/agent.queue, AND sensitive fields MUST be masked
            JsonNode createdEvent = agentQueueEvents.poll(5, TimeUnit.SECONDS);
            assertNotNull(createdEvent, "Agent1 must receive CREATED event over WebSocket");
            assertEquals("CREATED", createdEvent.get("eventType").asText());
            JsonNode queueConv = createdEvent.get("conversation");
            assertEquals(convId, queueConv.get("id").asLong());
            assertEquals("", queueConv.get("customer").get("email").asText(), "Email must be masked on shared agent queue");
            assertTrue(queueConv.get("customer").get("phone").isNull(), "Phone must be masked on shared agent queue");
            assertFalse(queueConv.get("lastMessagePreview").asText().contains(secretFirstMsg),
                    "Private message content must NOT leak on shared /topic/agent.queue");

            // 2. Agent1 accepts conversation
            HttpResponse<String> acceptResp = postJson(agent1, "/api/conversations/" + convId + "/accept", null);
            assertEquals(200, acceptResp.statusCode());
            JsonNode c1Accepted = c1ConvEvents.poll(5, TimeUnit.SECONDS);
            assertNotNull(c1Accepted);
            // Drain CREATED if it arrived first
            if ("CREATED".equals(c1Accepted.get("eventType").asText())) {
                c1Accepted = c1ConvEvents.poll(5, TimeUnit.SECONDS);
            }
            assertNotNull(c1Accepted);
            assertEquals("ACCEPTED", c1Accepted.get("eventType").asText());

            // 3. Customer1 sends real-time STOMP message -> Agent1 receives it, Customer2 gets NOTHING
            String liveText = "Tin nhắn thật qua WebSocket STOMP 🚀 " + UUID.randomUUID();
            c1Session.send("/app/chat.send", new SendMessageRequest(convId, liveText, UUID.randomUUID().toString()));

            JsonNode receivedByAgent = waitForContent(agentMessages, liveText, 5);
            assertNotNull(receivedByAgent, "Agent1 must receive customer1's message over /user/queue/messages");
            assertEquals("customer1", receivedByAgent.get("senderUsername").asText());

            JsonNode leakedToC2 = c2Messages.poll(400, TimeUnit.MILLISECONDS);
            assertNull(leakedToC2, "Customer2 MUST NOT receive customer1's private message!");

            // 4. Agent1 sends typing indicator -> Customer1 receives it
            a1Session.send("/app/chat.typing", new TypingRequest(convId, true));
            JsonNode typingEvt = c1Typing.poll(5, TimeUnit.SECONDS);
            assertNotNull(typingEvt, "Customer1 must receive typing indicator from agent1");
            assertTrue(typingEvt.get("typing").asBoolean());

            // 5. Agent1 marks read -> Customer1 receives read receipt
            a1Session.send("/app/chat.read", new ReadReceiptRequest(convId));
            JsonNode receiptEvt = c1Receipts.poll(5, TimeUnit.SECONDS);
            assertNotNull(receiptEvt, "Customer1 must receive read receipt from agent1");
            assertEquals("agent1", receiptEvt.get("readerUsername").asText());
            assertTrue(receiptEvt.get("updatedCount").asInt() >= 1);
        } finally {
            c1Session.disconnect();
            c2Session.disconnect();
            a1Session.disconnect();
            stompClient.stop();
        }
    }

    @Test
    void customerSubscribingToAgentQueueIsRejectedOverRealStomp() throws Exception {
        AuthSession customer1 = login("customer1", "customer123");
        WebSocketStompClient stompClient = createStompClient();
        CountDownLatch errorLatch = new CountDownLatch(1);

        WebSocketHttpHeaders headers = new WebSocketHttpHeaders();
        headers.add("Origin", "http://localhost:" + port);
        headers.add("Cookie", "SUPPORTFLOW_SESSION=" + customer1.sessionCookie());

        StompSession session = stompClient.connectAsync(
                "ws://127.0.0.1:" + port + "/ws",
                headers,
                new StompHeaders(),
                new StompSessionHandlerAdapter() {
                    @Override
                    public void handleException(StompSession s, StompCommand cmd, StompHeaders h, byte[] p, Throwable ex) {
                        errorLatch.countDown();
                    }

                    @Override
                    public void handleTransportError(StompSession s, Throwable ex) {
                        errorLatch.countDown();
                    }
                }
        ).get(5, TimeUnit.SECONDS);

        try {
            session.subscribe("/topic/agent.queue", new StompFrameHandler() {
                @Override
                public Type getPayloadType(StompHeaders h) {
                    return byte[].class;
                }

                @Override
                public void handleFrame(StompHeaders h, Object payload) {
                }
            });
            assertTrue(errorLatch.await(3, TimeUnit.SECONDS),
                    "Server must send STOMP ERROR / close session when customer subscribes to /topic/agent.queue");
        } finally {
            if (session.isConnected()) {
                session.disconnect();
            }
            stompClient.stop();
        }
    }

    private JsonNode waitForContent(BlockingQueue<JsonNode> queue, String expectedContent, long timeoutSeconds)
            throws InterruptedException {
        long deadline = System.currentTimeMillis() + TimeUnit.SECONDS.toMillis(timeoutSeconds);
        while (System.currentTimeMillis() < deadline) {
            long wait = Math.max(50, deadline - System.currentTimeMillis());
            JsonNode msg = queue.poll(wait, TimeUnit.MILLISECONDS);
            if (msg != null && expectedContent.equals(msg.path("content").asText())) {
                return msg;
            }
        }
        return null;
    }

    private void subscribeJson(StompSession session, String destination, BlockingQueue<JsonNode> sink) {
        session.subscribe(destination, new StompFrameHandler() {
            @Override
            public Type getPayloadType(StompHeaders headers) {
                return byte[].class;
            }

            @Override
            public void handleFrame(StompHeaders headers, Object payload) {
                try {
                    sink.add(objectMapper.readTree((byte[]) payload));
                } catch (Exception e) {
                    fail("Invalid JSON payload on " + destination + ": " + e.getMessage());
                }
            }
        });
    }

    private WebSocketStompClient createStompClient() {
        WebSocketStompClient client = new WebSocketStompClient(new StandardWebSocketClient());
        MappingJackson2MessageConverter converter = new MappingJackson2MessageConverter();
        converter.setObjectMapper(objectMapper);
        client.setMessageConverter(converter);
        return client;
    }

    private StompSession connect(WebSocketStompClient client, String sessionCookie) throws Exception {
        WebSocketHttpHeaders headers = new WebSocketHttpHeaders();
        headers.add("Origin", "http://localhost:" + port);
        headers.add("Cookie", "SUPPORTFLOW_SESSION=" + sessionCookie);
        return client.connectAsync(
                "ws://127.0.0.1:" + port + "/ws",
                headers,
                new StompHeaders(),
                new StompSessionHandlerAdapter() {}
        ).get(5, TimeUnit.SECONDS);
    }

    private AuthSession login(String username, String password) throws Exception {
        CookieManager cookieManager = new CookieManager();
        HttpClient client = HttpClient.newBuilder()
                .cookieHandler(cookieManager)
                .followRedirects(HttpClient.Redirect.NEVER)
                .build();

        HttpResponse<String> loginPage = client.send(
                HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + "/login")).GET().build(),
                HttpResponse.BodyHandlers.ofString());

        Matcher m = Pattern.compile("name=\"_csrf\" value=\"([^\"]+)\"").matcher(loginPage.body());
        assertTrue(m.find(), "CSRF input must exist on /login");
        String csrf = m.group(1);

        String form = "username=" + URLEncoder.encode(username, StandardCharsets.UTF_8)
                + "&password=" + URLEncoder.encode(password, StandardCharsets.UTF_8)
                + "&_csrf=" + URLEncoder.encode(csrf, StandardCharsets.UTF_8);

        HttpResponse<String> loginResp = client.send(
                HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + "/login"))
                        .header("Content-Type", "application/x-www-form-urlencoded")
                        .POST(HttpRequest.BodyPublishers.ofString(form))
                        .build(),
                HttpResponse.BodyHandlers.ofString());
        assertEquals(302, loginResp.statusCode(), "Login should redirect on success");
        assertFalse(loginResp.headers().firstValue("Location").orElse("").contains("error=true"));

        // Follow the post-login redirect (just like a browser) so Spring Security writes the rotated XSRF-TOKEN cookie
        String location = loginResp.headers().firstValue("Location").orElse("/store");
        URI redirectUri = location.startsWith("http") ? URI.create(location) : URI.create("http://127.0.0.1:" + port + location);
        HttpResponse<String> landingPage = client.send(
                HttpRequest.newBuilder(redirectUri).GET().build(),
                HttpResponse.BodyHandlers.ofString());

        String sessionCookie = cookieManager.getCookieStore().getCookies().stream()
                .filter(c -> "SUPPORTFLOW_SESSION".equals(c.getName()))
                .map(java.net.HttpCookie::getValue)
                .findFirst()
                .orElseThrow(() -> new AssertionError("Missing SUPPORTFLOW_SESSION cookie"));

        String xsrfToken = cookieManager.getCookieStore().getCookies().stream()
                .filter(c -> "XSRF-TOKEN".equals(c.getName()))
                .map(java.net.HttpCookie::getValue)
                .findFirst()
                .orElseGet(() -> {
                    Matcher xm = Pattern.compile("name=\"_csrf\" content=\"([^\"]+)\"").matcher(landingPage.body());
                    return xm.find() ? xm.group(1) : "";
                });

        return new AuthSession(sessionCookie, xsrfToken, client);
    }

    private HttpResponse<String> postJson(AuthSession auth, String path, Object body) throws Exception {
        String json = body == null ? "" : objectMapper.writeValueAsString(body);
        HttpRequest.Builder builder = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + path))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(json));
        if (!auth.xsrfToken().isEmpty()) {
            builder.header("X-XSRF-TOKEN", auth.xsrfToken());
        }
        return auth.client().send(builder.build(), HttpResponse.BodyHandlers.ofString());
    }
}
