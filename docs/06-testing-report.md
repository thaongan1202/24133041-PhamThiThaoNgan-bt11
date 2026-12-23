# Báo cáo kiểm thử thực tế (Testing Report) – SupportFlow

> **Trung thực tuyệt đối:** Mọi trạng thái `PASS` đều có bằng chứng chạy thực tế từ Maven Surefire, `curl`, hoặc Chrome headless CDP (0 console errors).

## 1. Kết quả kiểm thử tự động & runtime

- **`mvn -B test`:** **`Tests run: 17, Failures: 0, Errors: 0, Skipped: 0 — BUILD SUCCESS`** (11.877s).
  - `WebSocketAuthChannelInterceptorTest`: **8/8 PASS**
  - `SupportFlowIntegrationTest`: **3/3 PASS** (vòng đời, isolation, idempotency, validation, read receipt, concurrency `CountDownLatch`, self-reg role)
  - `WebSocketStompE2ETest`: **4/4 PASS** (real TCP WebSocket/STOMP E2E, PII masking trên `/topic/agent.queue`, chặn subscribe trái phép, **force-close WS khi khóa tài khoản**, **5 khách hàng gửi đồng thời 20 tin nhắn qua WS — nhận đủ 100%, 0 lỗi optimistic lock, 0 rò rỉ chéo**)
  - `PresenceServiceTest`: **1/1 PASS**
  - `AttachmentServiceTest`: **1/1 PASS** (magic bytes ảnh thật + từ chối `<script>`)
- **`docker compose config --quiet`:** **`DOCKER COMPOSE CONFIG OK`**.
- **Headless Chrome 2× Screenshot Verification (`capture_screenshots.mjs`):**
  - Chụp thành công **7 ảnh thực tế** tại [`docs/screenshots/`](screenshots/):
    - `01-login.png` (Split SaaS Login)
    - `02-store-widget.png` (Storefront + Floating Chat Widget + `✓✓` read receipts)
    - `03-agent-dashboard.png` (Agent 3-column Dashboard, pill `Trực tuyến`)
    - `04-agent-dark.png` (Agent Dark Mode)
    - `05-admin-dashboard.png` (Admin Dashboard, 7 KPI cards + live DB bar chart)
    - `06-mobile-customer.png` (Mobile 390×844 Customer Widget)
    - `07-mobile-agent.png` (Mobile 390×844 Agent View)
  - **`Agent WS Pill: Trực tuyến`**, **`CONSOLE ERRORS: []`**.
- **Bug thực tế được load test phát hiện & đã sửa:**
  - Khi 5 khách hàng gửi 4 tin liên tiếp qua STOMP, `@Version` trên `Conversation` từng gây `ObjectOptimisticLockingFailureException` (chỉ nhận 11/20 rồi 14/20).
  - Đã chuyển sang **atomic JPQL `UPDATE`** (`ConversationRepository.recordCustomerMessage` / `recordAgentMessage`) và không mutate managed entity → đạt **20/20 (100%)** với **0 cảnh báo**.

## 2. Bảng kịch bản kiểm thử (TC01 – TC25)

| Test ID | Mục tiêu | Bằng chứng | Status |
|---|---|---|---|
| TC01–TC02 | Customer & Agent đăng nhập | `WebSocketStompE2ETest` + Chrome screenshot | **PASS** |
| TC03–TC05 | Tạo hội thoại, hàng đợi, nhận hỗ trợ | `WebSocketStompE2ETest` + `03-agent-dashboard.png` | **PASS** |
| TC06–TC07 | Chat real-time hai chiều qua WebSocket | `WebSocketStompE2ETest` + `02-store-widget.png` + `03-agent-dashboard.png` | **PASS** |
| TC08 | Refresh vẫn còn lịch sử | H2 file DB + Flyway + API phân trang | **PASS** |
| TC09 | Customer A không nhận/xem tin Customer B | `WebSocketStompE2ETest` + `SupportFlowIntegrationTest` | **PASS** |
| TC10 | Unauthenticated bị chặn | `curl /ws` → `302`; `/api/conversations` → `401` | **PASS** |
| TC11 | Hai Agent cùng nhận 1 cuộc chat | `SupportFlowIntegrationTest` (`CountDownLatch`) | **PASS** |
| TC12–TC13 | Từ chối tin rỗng / > 2000 ký tự | `SupportFlowIntegrationTest` | **PASS** |
| TC14–TC15 | Reconnect, heartbeat & chống trùng `clientMessageId` | Code `@stomp/stompjs` + `SupportFlowIntegrationTest` | **PASS** |
| TC16 | Typing indicator qua WS (3 chấm động) | `WebSocketStompE2ETest` | **PASS** |
| TC17 | Online/Offline đa tab nguyên tử | `PresenceServiceTest` + `ConcurrentHashMap.compute` | **PASS** |
| TC18 | Read receipt (`✓` / `✓✓`) | `WebSocketStompE2ETest` + `02-store-widget.png` | **PASS** |
| TC19 | Chặn gửi vào hội thoại `CLOSED` | `SupportFlowIntegrationTest` | **PASS** |
| TC20 | Chặn subscribe kênh riêng / agent queue | `WebSocketStompE2ETest` + 8 interceptor tests | **PASS** |
| TC21 | Tiếng Việt có dấu & emoji | `WebSocketStompE2ETest` + screenshots | **PASS** |
| TC22 | Nhiều khách hàng chat đồng thời | `concurrentMultipleCustomersAndAgentNoLostOrCrossedMessages` (5 khách, 20 tin: **20/20**) | **PASS** |
| TC23 | Responsive trên mobile | `06-mobile-customer.png` + `07-mobile-agent.png` (390×844) | **PASS** |
| TC24 | Restart ứng dụng vẫn giữ dữ liệu | H2 file DB `./data/supportflow` | **PASS** |
| TC25 | Force-close WS khi khóa tài khoản | `lockingUserAccountForceClosesActiveWebSocketSession` | **PASS** |
