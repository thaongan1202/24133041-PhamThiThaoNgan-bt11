# Bộ 32 câu hỏi vấn đáp ôn thi – SupportFlow (Cơ bản → Nâng cao)

Mỗi câu hỏi đều chỉ rõ **file**, **class/method**, và cách trả lời ngắn gọn, dễ nhớ khi trình bày trước giảng viên.

---

## Phần A: Kiến thức nền tảng WebSocket & HTTP

### 1. WebSocket khác HTTP ở đâu?
- **Trả lời ngắn gọn:** HTTP là request-response một chiều, kết nối đóng/mở lại theo chu kỳ; WebSocket (RFC 6455) bắt đầu bằng HTTP Upgrade rồi chuyển thành kết nối TCP hai chiều đồng thời (full-duplex) sống lâu, header frame cực nhỏ.
- **Liên hệ code:** Endpoint `/ws` trong `src/main/java/com/supportflow/config/WebSocketConfig.java`.

### 2. Vì sao sử dụng WebSocket thay vì AJAX Polling?
- Polling tốn băng thông (lặp lại HTTP header mỗi vài giây), tăng tải DB và có độ trễ. WebSocket đẩy tin tức thì ngay khi server lưu xong.

### 3. Quá trình Handshake WebSocket diễn ra như thế nào?
- Client gửi `GET /ws` kèm `Upgrade: websocket`, `Connection: Upgrade`, `Sec-WebSocket-Key`, `Sec-WebSocket-Version: 13`. Server trả `101 Switching Protocols` kèm `Sec-WebSocket-Accept` (SHA-1 + GUID).

### 4. `ws://` và `wss://` khác nhau thế nào?
- `ws://` không mã hóa (chạy local dev), `wss://` chạy qua TLS (HTTPS) chống nghe lén và MITM.
- **File:** `src/main/resources/static/js/common.js` (`proto = window.location.protocol === 'https:' ? 'wss:' : 'ws:'`).

### 5. WebSocket frame, masking và opcode là gì?
- Frame là gói dữ liệu nhỏ sau handshake. Opcode `0x1` (Text), `0x2` (Binary), `0x8` (Close), `0x9` (Ping), `0xA` (Pong). Client bắt buộc phải mask frame gửi lên server để chống cache poisoning.

### 6. Ping/Pong dùng để làm gì?
- Ping/Pong là control frame giữ kết nối sống (keepalive) và kiểm tra đối phương còn phản hồi không. Ở tầng STOMP, SupportFlow cấu hình heartbeat `10000ms` cả 2 chiều.

### 7. So sánh WebSocket với Server-Sent Events (SSE)?
- SSE chạy trên HTTP, chỉ **1 chiều** Server → Client và chỉ text UTF-8 (có sẵn auto-reconnect). WebSocket **2 chiều** full-duplex, hợp với live chat có typing, read receipt và gửi tin hai chiều.

---

## Phần B: STOMP & Spring Boot WebSocket

### 8. WebSocket và STOMP khác nhau thế nào?
- WebSocket là tầng truyền vận (chỉ gửi text/binary frame thô). STOMP 1.2 là giao thức con (sub-protocol) định nghĩa lệnh `CONNECT`, `SUBSCRIBE`, `SEND`, `MESSAGE`, `DISCONNECT` và `destination` để định tuyến tin nhắn.

### 9. Vì sao cần Message Broker?
- Broker quản lý danh sách ai đang `SUBSCRIBE` destination nào và định tuyến `MESSAGE` đến đúng người nhận mà Controller không phải tự quản lý từng socket thô.

### 10. Simple Broker khác External Broker (RabbitMQ/ActiveMQ) ra sao?
- Simple Broker chạy ngay trong RAM của Spring Boot (nhanh, gọn cho 1 server). External Broker chạy ngoài, hỗ trợ cluster nhiều server và đảm bảo message không mất khi restart node app.
- **File:** `WebSocketConfig.configureMessageBroker(...)`.

### 11. `@MessageMapping` hoạt động thế nào?
- Giống `@RequestMapping` của REST nhưng dành cho STOMP frame `SEND`. Kết hợp prefix `/app`, `@MessageMapping("/chat.send")` nhận frame gửi tới `/app/chat.send`.
- **File:** `src/main/java/com/supportflow/websocket/ChatWebSocketController.java`.

### 12. `SimpMessagingTemplate` làm gì?
- Cho phép server chủ động đẩy STOMP message tới bất kỳ topic hoặc user queue nào từ Service layer (sau khi chắc chắn đã lưu DB xong).
- **File:** `src/main/java/com/supportflow/service/RealtimeNotificationService.java`.

### 13. Vì sao chọn `SimpMessagingTemplate` thay vì `@SendTo`?
- Vì ta cần kiểm soát chặt chẽ: **lưu DB thành công trước**, sau đó mới gửi riêng cho đúng 2 người (`customer` và `assigned agent`), không broadcast bừa bãi.

### 14. Destination `/app`, `/topic`, `/queue`, `/user` khác nhau thế nào?
- `/app/**`: đi vào Controller xử lý nghiệp vụ.
- `/topic/**`: kênh pub/sub broadcast (vd `/topic/agent.queue`, `/topic/presence`).
- `/queue/**`: kênh điểm-điểm.
- `/user/queue/**`: Spring tự ánh xạ thành session riêng của đúng user `Principal`.

### 15. Khi nhấn nút "Gửi", tin nhắn đi qua những class và method nào?
1. JS (`customer-widget.js` / `agent-dashboard.js`): `sendCurrentMessage()` → `stomp.publish('/app/chat.send', ...)` kèm `clientMessageId`.
2. `WebSocketAuthChannelInterceptor.preSend(...)`: kiểm tra đã đăng nhập & destination bắt đầu bằng `/app/`.
3. `ChatWebSocketController.sendMessage(...)`: kiểm tra rate limit qua `WebSocketRateLimiter.allow(...)`.
4. `MessageService.sendTextMessage(...)`: validate độ dài, kiểm tra quyền gửi & `status != CLOSED`, chống trùng `clientMessageId`, lưu vào `messages` qua `MessageRepository`.
5. `RealtimeNotificationService.sendMessageToUser(...)`: gọi `SimpMessagingTemplate.convertAndSendToUser(...)` gửi cho Customer & Agent.
6. Frontend: `onIncomingMessage(...)` deduplicate và render an toàn bằng `escapeHtml`.

### 16. Làm sao chứng minh hệ thống dùng WebSocket thật (không phải polling)?
- Mở DevTools → Network → lọc `WS`, tải lại trang sẽ thấy kết nối `/ws` mã **`101 Switching Protocols`**, chuyển sang tab `Messages` thấy rõ các frame STOMP `CONNECT`, `CONNECTED`, `SUBSCRIBE`, `SEND`, `MESSAGE` theo thời gian thực.

---

## Phần C: Bảo mật & Cô lập dữ liệu

### 17. Làm thế nào server biết tin nhắn thuộc về ai?
- Server **không tin** `senderId` từ JSON client gửi lên. Mọi danh tính đều lấy trực tiếp từ `Principal` đã xác thực qua Spring Security (`principal.getName()`).

### 18. Làm thế nào để khách hàng A không nhận nhầm tin nhắn của khách hàng B?
- Hai lớp bảo vệ:
  1. Gửi bằng `convertAndSendToUser(username, "/queue/messages", dto)`.
  2. `WebSocketAuthChannelInterceptor` chặn mọi frame `SUBSCRIBE` tới `/user/{other}/queue/...`.
  3. REST API kiểm tra `ConversationService.assertCanAccessPrivateMessages(...)`.

### 19. Người dùng chưa đăng nhập có kết nối WebSocket được không?
- Không. `SecurityConfig` yêu cầu xác thực với `/ws/**` và `WebSocketAuthChannelInterceptor` từ chối mọi STOMP `CONNECT` có `Principal == null`.

### 20. Customer có thể đăng ký nghe `/topic/agent.queue` để xem khách hàng khác chờ không?
- Không. `WebSocketAuthChannelInterceptor` kiểm tra role `ROLE_AGENT` hoặc `ROLE_ADMIN` khi `SUBSCRIBE /topic/agent.queue`. Có unit test `customerCannotSubscribeToAgentQueue()` kiểm chứng.

### 21. Người dùng tự đăng ký tài khoản có thể tự gửi `role: "ADMIN"` để chiếm quyền không?
- Không. `RegisterRequest` không có trường `role`, và `UserService.registerCustomer(...)` luôn hardcode gán `ROLE_CUSTOMER`.

### 22. Chống XSS trong tin nhắn chat như thế nào?
- Mọi nội dung do người dùng gửi đều đi qua `SupportFlow.escapeHtml(...)` trong `common.js` trước khi chèn vào DOM.

### 23. Chống CSWSH (Cross-Site WebSocket Hijacking) như thế nào?
- Cấu hình danh sách origin cụ thể qua `app.websocket.allowed-origins` (không dùng `*`) và đặt cookie session `SameSite=Lax`, `HttpOnly=true`.

---

## Phần D: Concurrency, Độ tin cậy & Nâng cao

### 24. Tại sao vừa cần REST API vừa cần WebSocket?
- REST tốt cho phân trang, upload ảnh multipart, export file, trả HTTP status `409 Conflict`, CRUD admin. WebSocket tốt cho đẩy tin real-time, typing, read receipt và presence.

### 25. Vì sao WebSocket không tự thay thế database?
- WebSocket chỉ là đường truyền. Nếu không lưu DB trước khi gửi, refresh trang hoặc restart server sẽ mất sạch lịch sử chat.

### 26. Khi hai nhân viên cùng nhấn "Nhận hỗ trợ" một lúc thì xử lý thế nào?
- Dùng **atomic conditional UPDATE** trong `ConversationRepository.atomicAcceptConversation(...)`:
  `UPDATE Conversation c SET c.agent.id = :agentId, c.status = 'ACTIVE' WHERE c.id = :id AND c.status = 'WAITING' AND c.agent IS NULL`.
- Chỉ 1 thread cập nhật được `1` dòng; thread còn lại nhận `0` → trả `ConflictException` (`HTTP 409`). Đã có test đa luồng `twoAgentsAcceptingSameConversationOnlyOneSucceeds()` kiểm chứng.

### 27. Khi rớt mạng rồi kết nối lại thì chuyện gì xảy ra?
- `@stomp/stompjs` tự reconnect sau 3 giây, `clearSubs()` xóa subscription cũ tránh nhân đôi, đăng ký lại kênh mới, rồi gọi `GET /api/conversations/{id}/messages/missed?afterId=...` để bù tin nhắn bỏ lỡ.

### 28. Làm sao chống lưu trùng tin nhắn khi client retry?
- Client tạo `clientMessageId` (UUID) cho mỗi tin nhắn. Bảng `messages` có constraint `UNIQUE (conversation_id, client_message_id)`. Nếu trùng, server trả lại bản ghi cũ thay vì tạo dòng mới.

### 29. Xử lý Online/Offline thế nào khi 1 user mở nhiều tab?
- `PresenceService` lưu `Map<username, Set<sessionId>>`. User chỉ chuyển sang Offline khi **tab cuối cùng** đóng lại (`sessions.isEmpty()`).

### 30. Typing indicator có lưu vào database không? Tại sao?
- Không. Typing là trạng thái tạm thời (ephemeral), lưu DB sẽ gây ghi thừa cực lớn. Client tự ẩn typing sau 3.5s nếu không có event mới.

### 31. Hạn chế của Simple Broker và cách mở rộng lên nhiều server?
- Simple Broker và `PresenceService` nằm trong RAM từng node. Khi chạy nhiều server cần chuyển sang **External STOMP Broker Relay** (RabbitMQ/ActiveMQ) và lưu Presence/RateLimit trong **Redis**.

### 32. Theo em, đâu là phần nâng cao nhất trong dự án?
- Có 3 điểm nhấn lớn:
  1. Bảo mật STOMP frame (`CONNECT`/`SUBSCRIBE`/`SEND`) + cô lập kênh riêng tư.
  2. Atomic conditional update chống race condition khi 2 Agent cùng nhận 1 khách hàng (có test `CountDownLatch`).
  3. Độ tin cậy real-time: idempotency bằng `clientMessageId`, multi-tab presence, heartbeat, auto-reconnect và đồng bộ tin nhắn bị bỏ lỡ.
