# Nghiên cứu chuyên sâu về WebSocket & STOMP (Liên hệ trực tiếp với SupportFlow)

> Tài liệu thuộc Phase 1 – Research của dự án **SupportFlow (`spring-boot-websocket-livechat`)**.  
> Mọi khái niệm lý thuyết đều liên hệ trực tiếp tới các class, method và cấu hình thực tế trong source code.

---

## 1. WebSocket là gì?

**WebSocket** (được chuẩn hóa tại **RFC 6455**) là giao thức truyền thông hai chiều đồng thời (**full-duplex**) hoạt động trên **một kết nối TCP duy nhất** và lâu dài giữa client (trình duyệt) và server.  
Khác với HTTP vốn chỉ trao đổi theo chu kỳ *request → response*, sau khi hoàn tất quá trình bắt tay (**Opening Handshake**), cả client và server đều có thể chủ động gửi dữ liệu bất cứ lúc nào với phần header cực nhỏ.

Trong SupportFlow, WebSocket được kích hoạt tại endpoint `/ws` trong file [`WebSocketConfig.java`](../src/main/java/com/supportflow/config/WebSocketConfig.java).

---

## 2. HTTP hoạt động như thế nào và hạn chế với ứng dụng chat real-time?

HTTP là giao thức **stateless** dựa trên mô hình **Request–Response**:
1. Client gửi yêu cầu HTTP (ví dụ `GET /messages`).
2. Server xử lý và trả về HTTP response rồi kết thúc chu kỳ.
3. Server **không thể tự ý đẩy tin nhắn mới** xuống client nếu client không chủ động hỏi lại.

**Hạn chế khi dùng HTTP thuần cho Live Chat:**
- **Độ trễ (Latency):** Phải đợi client hỏi lại mới biết có tin nhắn mới.
- **Lãng phí băng thông & tài nguyên:** Mỗi HTTP request đều mang theo lượng lớn header (Cookie, User-Agent, Accept, CSRF...) dù không có tin nhắn mới nào.
- **Tăng tải database/server:** Hàng trăm khách hàng cùng gọi API mỗi 1–2 giây tạo ra lượng lớn truy vấn dư thừa.

---

## 3. So sánh HTTP Polling, Long Polling, SSE và WebSocket

Xem phân tích chi tiết tại [`02-technology-comparison.md`](02-technology-comparison.md).

Tóm tắt nhanh: **WebSocket** là lựa chọn tối ưu cho chat hỗ trợ khách hàng vì hỗ trợ **full-duplex thực sự** (cả khách hàng và nhân viên vừa gửi tin nhắn, vừa gửi tín hiệu *typing*, vừa nhận *read receipt* trên cùng một kết nối TCP).

---

## 4. WebSocket Handshake, HTTP Upgrade & `101 Switching Protocols`

Kết nối WebSocket bắt đầu bằng một yêu cầu **HTTP/1.1 GET** hợp lệ kèm các header đặc biệt:

```http
GET /ws HTTP/1.1
Host: localhost:8080
Upgrade: websocket
Connection: Upgrade
Sec-WebSocket-Key: dGhlIHNhbXBsZSBub25jZQ==
Sec-WebSocket-Version: 13
Origin: http://localhost:8080
```

Nếu server chấp nhận (và `Origin` hợp lệ theo `app.websocket.allowed-origins`), server trả về mã **HTTP `101 Switching Protocols`**:

```http
HTTP/1.1 101 Switching Protocols
Upgrade: websocket
Connection: Upgrade
Sec-WebSocket-Accept: s3pPLMBiTxaQ9kYGzzhZRbK+xOo=
```

Giá trị `Sec-WebSocket-Accept` được tính bằng `Base64(SHA-1(Sec-WebSocket-Key + "258EAFA5-E914-47DA-95CA-C5AB0DC85B11"))` theo RFC 6455 để xác nhận server thực sự hiểu giao thức WebSocket (tránh proxy hiểu nhầm).  
Sau bước này, kết nối TCP **ngừng nói HTTP** và chuyển sang **WebSocket Framing Protocol**.

---

## 5. Full-duplex Communication

**Full-duplex** nghĩa là dữ liệu đi theo cả hai chiều (Client → Server và Server → Client) **đồng thời, độc lập**, không phải đợi chiều này kết thúc mới được gửi chiều kia.  
Trong SupportFlow, trên cùng 1 kết nối `/ws`:
- Client có thể đang gửi `/app/chat.typing`
- Server đồng thời đẩy `/user/queue/messages`, `/user/queue/receipts`, `/topic/presence`.

---

## 6. WebSocket Frame, Masking & Opcode

Sau handshake, dữ liệu được đóng gói thành các **frame nhị phân nhỏ**:
- **FIN (1 bit):** Đánh dấu frame cuối cùng của message.
- **Opcode (4 bit):**
  - `0x0`: Continuation frame
  - `0x1`: Text frame (UTF-8 — STOMP sử dụng frame này)
  - `0x2`: Binary frame
  - `0x8`: Connection Close frame
  - `0x9`: Ping frame (control frame, payload ≤ 125 byte)
  - `0xA`: Pong frame (control frame phản hồi Ping)
- **MASK (1 bit) & Masking-key (4 byte):** Theo RFC 6455, **mọi frame gửi từ client lên server đều bắt buộc phải mask** để chống tấn công cache poisoning qua proxy. Server gửi xuống client thì không mask.
- **Payload length:** 7 bit (≤125B), 7+16 bit (≤64KB), hoặc 7+64 bit.

---

## 7. Ping/Pong & Đóng kết nối

- **Ping (`0x9`) / Pong (`0xA`):** Dùng làm cơ chế giữ kết nối (keepalive) và kiểm tra đối phương còn sống. Khi nhận Ping, đầu nhận phải trả về Pong kèm payload giống hệt.
- **Đóng kết nối (`0x8`):** Bắt đầu bằng *Close Handshake* để hai bên đóng TCP socket gọn gàng thay vì ngắt đột ngột.

Ở tầng STOMP trong SupportFlow, chúng ta còn cấu hình **STOMP Heartbeat** (`10000ms` chiều gửi & nhận) tại:
- Server: `WebSocketConfig.configureMessageBroker(...)` (`ThreadPoolTaskScheduler` tên `ws-heartbeat-`).
- Client: `common.js` (`heartbeatIncoming: 10000`, `heartbeatOutgoing: 10000`).

---

## 8. Sự khác nhau giữa `ws://` và `wss://`

| Tiêu chí | `ws://` | `wss://` |
|---|---|---|
| Mã hóa | Không mã hóa (plaintext) | Mã hóa qua **TLS** (tương tự HTTPS) |
| Cổng mặc định | 80 | 443 |
| Bảo mật | Dễ bị nghe lén / MITM | Bảo vệ tính bí mật & toàn vẹn dữ liệu |
| Môi trường dùng | Local dev (`http://localhost:8080`) | Production (`https://...`) |

Trong `common.js`, URL kết nối tự động chọn `wss:` khi trang chạy qua `https:` và `ws:` khi chạy `http:`:
```js
const proto = window.location.protocol === 'https:' ? 'wss:' : 'ws:';
const brokerURL = `${proto}//${window.location.host}/ws`;
```

---

## 9. STOMP hoạt động trên WebSocket như thế nào?

WebSocket chỉ cung cấp "đường ống" gửi text/binary frame thô — nó **không quy định** cách định tuyến phòng chat, cách subscribe, hay format header.  
**STOMP 1.2 (Simple Text Oriented Messaging Protocol)** là giao thức con (sub-protocol) chạy bên trên WebSocket, mô phỏng cấu trúc HTTP:

```text
COMMAND
header1:value1
header2:value2

Body payload^@
```

**Các STOMP frame chính:**
- `CONNECT` / `CONNECTED`: Khởi tạo phiên STOMP, thương lượng `accept-version:1.2` và `heart-beat`.
- `SUBSCRIBE`: Đăng ký nhận tin từ `destination` (kèm `id` duy nhất).
- `SEND`: Gửi tin nhắn tới một `destination` (trong SupportFlow chỉ cho phép `/app/**`).
- `MESSAGE`: Server đẩy dữ liệu tới các client đang subscribe.
- `DISCONNECT`: Ngắt phiên có trật tự (kèm `receipt` nếu cần).

---

## 10. Message Broker: Simple Broker vs External Broker

- **Message Broker** là thành phần trung gian nhận message từ ứng dụng và chuyển tiếp tới đúng các client đã `SUBSCRIBE` vào destination tương ứng.
- **Simple Broker (in-memory):** Tích hợp sẵn trong Spring (`registry.enableSimpleBroker("/topic", "/queue")`). Rất phù hợp cho **Modular Monolith** quy mô đơn server, dễ demo và giải thích.
- **External Broker (RabbitMQ, ActiveMQ):** Kết nối qua `enableStompBrokerRelay(...)`, hỗ trợ cluster nhiều server, persistence ở tầng broker, và HA.

---

## 11. Các thành phần Spring Messaging dùng trong SupportFlow

- `@MessageMapping("/chat.send")` (`ChatWebSocketController.java`): Tiếp nhận frame `SEND` gửi tới `/app/chat.send` (tiền tố `/app` tự động ghép).
- `@SendTo` / `@SendToUser`: Tự động gửi giá trị trả về tới một topic hoặc user queue. (SupportFlow ưu tiên dùng **`SimpMessagingTemplate`** rõ ràng hơn để kiểm soát điều kiện lưu DB thành công trước khi gửi và định tuyến đúng 2 phía).
- `SimpMessagingTemplate.convertAndSendToUser(username, "/queue/messages", dto)` (`RealtimeNotificationService.java`): Gửi tin nhắn riêng tư tới đúng user đã xác thực.
- **Destination:**
  - `/app/**`: Client gửi vào Controller xử lý nghiệp vụ.
  - `/topic/agent.queue`: Chỉ `ROLE_AGENT` / `ROLE_ADMIN` subscribe (thông báo cuộc hội thoại chờ mới).
  - `/topic/presence`: User đã đăng nhập subscribe trạng thái online/offline.
  - `/user/queue/**`: Kênh riêng tư tự động ánh xạ theo `Principal` của từng user.

---

## 12. WebSocket Session vs HTTP Session & Authentication/Authorization

- **HTTP Session** (`SUPPORTFLOW_SESSION` cookie): Được Spring Security tạo khi người dùng đăng nhập qua form `/login`.
- **WebSocket Session**: Kết nối TCP lâu dài được nâng cấp từ HTTP handshake. Spring Security tự gắn `Principal` từ HTTP session vào WebSocket session tại thời điểm handshake.
- **Authorization theo từng frame:** Vì kết nối sống lâu, SupportFlow triển khai [`WebSocketAuthChannelInterceptor.java`](../src/main/java/com/supportflow/websocket/WebSocketAuthChannelInterceptor.java) kiểm tra:
  - `CONNECT`: Từ chối nếu `Principal == null`.
  - `SUBSCRIBE`: Chặn customer subscribe `/topic/agent.queue` hoặc `/user/{other}/...`.
  - `SEND`: Chỉ cho phép gửi tới `/app/**`.

---

## 13. Reconnection, Heartbeat & Chống mất/trùng tin nhắn

1. **Auto-reconnect:** `@stomp/stompjs` tự động kết nối lại sau `reconnectDelay: 3000` ms khi mất mạng.
2. **Tránh duplicate subscription:** `common.js` gọi `clearSubs()` trước khi đăng ký lại các channel trong `onConnect`.
3. **Chống mất tin nhắn:** Khi kết nối lại thành công, client gọi `GET /api/conversations/{id}/messages/missed?afterId={lastMessageId}` để đồng bộ mọi tin nhắn bị lỡ trong lúc rớt mạng.
4. **Chống lưu trùng (Idempotency):** Client sinh `clientMessageId` (UUID) cho mỗi tin nhắn. Database áp dụng ràng buộc `UNIQUE (conversation_id, client_message_id)` (`uk_messages_client_id`).

---

## 14. Khả năng mở rộng nhiều server & Hạn chế kiến trúc hiện tại

**Hạn chế của kiến trúc hiện tại (Simple Broker + ConcurrentHashMap Presence):**
- Khi chạy **1 instance** Spring Boot: hoạt động chính xác, đơn giản, không cần dịch vụ phụ trợ.
- Khi scale ngang lên **2+ instances** phía sau Load Balancer:
  - Simple Broker nằm trong RAM từng node → client ở Node A sẽ không nhận được message gửi từ Node B.
  - `PresenceService` lưu map session trong RAM từng node.

**Hướng nâng cấp khi triển khai production đa server:**
1. Chuyển sang **External STOMP Broker Relay** (RabbitMQ / ActiveMQ).
2. Chuyển trạng thái Presence và Rate Limiter sang **Redis** (hoặc Redis Pub/Sub).
3. Bật **TLS (`wss://`)** qua Nginx / Reverse Proxy.
4. Sử dụng **PostgreSQL** (`docker-compose.yml` đã cấu hình sẵn profile `postgres`).
