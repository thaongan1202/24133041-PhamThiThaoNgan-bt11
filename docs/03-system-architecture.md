# Kiến trúc hệ thống SupportFlow

## 1. Kiến trúc tổng thể (Modular Monolith)

SupportFlow tuân theo kiến trúc phân tầng rõ ràng bên trong một **Modular Monolith** (dễ triển khai, dễ bảo trì, không over-engineering bằng Kafka/Redis/microservices khi chạy đơn server):

- **config**: `SecurityConfig`, `WebSocketConfig`, `AppProperties`, `DataInitializer`
- **controller**: Thymeleaf `PageController` + các REST Controller (`/api/**`)
- **websocket**: `ChatWebSocketController`, `WebSocketAuthChannelInterceptor`, `WebSocketEventListener`, `WebSocketRateLimiter`
- **service**: Nghiệp vụ tách biệt (`ConversationService`, `MessageService`, `PresenceService`, `RealtimeNotificationService`, `AttachmentService`, `RatingService`, `AnalyticsService`, `UserService`, `QuickReplyService`)
- **repository**: Spring Data JPA + atomic update query chống race condition
- **entity**: Mô hình quan hệ (`Role`, `User`, `Conversation`, `Message`, `Attachment`, `QuickReply`, `Rating`)
- **dto**: Java `record` thay thế Entity khi trả ra API/WebSocket
- **security**: `CustomUserDetails`, `CustomUserDetailsService`
- **exception**: `GlobalExceptionHandler` và domain exceptions

## 2. System Architecture Diagram

```mermaid
flowchart LR
    C["Customer Browser\n(Store + Chat Widget)"] -->|HTTP/REST + CSRF| SC["Spring Security Filter"]
    A["Agent Browser\n(3-Column Dashboard)"] -->|HTTP/REST + CSRF| SC
    AD["Admin Browser\n(Analytics & Agents)"] -->|HTTP/REST + CSRF| SC

    C <-->|WS/STOMP /ws| INT["WebSocketAuthChannelInterceptor"]
    A <-->|WS/STOMP /ws| INT

    SC --> REST["REST Controllers"]
    INT --> WSCTL["ChatWebSocketController"]

    REST --> SVC["Service Layer\n(Transaction & Validation)"]
    WSCTL --> SVC

    SVC --> DB[("H2 / PostgreSQL\n+ Flyway")]
    SVC --> BROKER["STOMP Simple Broker\n(/user/queue/*, /topic/*)"]
    SVC --> FS["Local File Storage\n(./uploads)"]

    BROKER --> C
    BROKER --> A
```

## 3. Use Case Diagram (Mermaid Flowchart)

```mermaid
flowchart LR
    Guest(["Khách vãng lai"])
    Customer(["Khách hàng\n(ROLE_CUSTOMER)"])
    Agent(["Nhân viên CSKH\n(ROLE_AGENT)"])
    Admin(["Quản trị viên\n(ROLE_ADMIN)"])

    Guest --> UC1["Đăng ký / Đăng nhập"]
    Customer --> UC2["Tạo cuộc hội thoại hỗ trợ"]
    Customer --> UC3["Gửi/nhận tin nhắn real-time & ảnh"]
    Customer --> UC4["Xem lịch sử & đánh giá sau khi đóng"]
    Customer --> UC5["Kết thúc hội thoại"]

    Agent --> UC6["Xem hàng đợi WAITING"]
    Agent --> UC7["Nhận hỗ trợ (Atomic Accept)"]
    Agent --> UC3
    Agent --> UC8["Dùng mẫu trả lời nhanh"]
    Agent --> UC9["Xuất lịch sử (.txt)"]
    Agent --> UC5

    Admin --> UC10["Xem thống kê thực từ DB"]
    Admin --> UC11["Quản lý tài khoản nhân viên"]
```

## 4. WebSocket Connection Sequence Diagram

```mermaid
sequenceDiagram
    participant B as Browser (@stomp/stompjs)
    participant S as Spring Security
    participant I as WebSocketAuthChannelInterceptor
    participant E as WebSocketEventListener
    participant P as PresenceService

    B->>S: HTTP GET /ws (Upgrade: websocket + SUPPORTFLOW_SESSION)
    S-->>B: 101 Switching Protocols
    B->>I: STOMP CONNECT (accept-version:1.2, heart-beat:10000,10000)
    I->>I: Kiểm tra Principal != null
    I-->>B: STOMP CONNECTED
    E->>P: registerSession(sessionId, username, role)
    P-->>B: MESSAGE /topic/presence (onlineAgentCount)
    B->>I: STOMP SUBSCRIBE /user/queue/messages, /typing, /receipts, /conversations, /errors
    I-->>B: Xác thực destination hợp lệ
```

## 5. Send Message Sequence Diagram

```mermaid
sequenceDiagram
    participant C as Customer Browser
    participant W as ChatWebSocketController
    participant R as WebSocketRateLimiter
    participant M as MessageService
    participant DB as Database (messages)
    participant N as RealtimeNotificationService
    participant A as Agent Browser

    C->>W: STOMP SEND /app/chat.send (conversationId, content, clientMessageId)
    W->>R: allow(principal.getName())
    alt Vượt giới hạn
        W->>N: sendErrorToUser(customer, RATE_LIMIT)
    else Hợp lệ
        W->>M: sendTextMessage(principal.getName(), request)
        M->>M: assertCanSendMessage + kiểm tra độ dài & status != CLOSED
        M->>DB: INSERT messages (UNIQUE conversation_id, client_message_id)
        DB-->>M: Saved Message (id, createdAt)
        M->>N: convertAndSendToUser(customer, /queue/messages, dto)
        M->>N: convertAndSendToUser(agent, /queue/messages, dto)
        N-->>C: STOMP MESSAGE (xác nhận đã lưu)
        N-->>A: STOMP MESSAGE (real-time)
    end
```

## 6. Conversation State Diagram

```mermaid
stateDiagram-v2
    [*] --> WAITING: Customer tạo hội thoại
    WAITING --> ACTIVE: Agent nhận hỗ trợ (atomic UPDATE WHERE status='WAITING' AND agent_id IS NULL)
    WAITING --> CLOSED: Customer hoặc Admin kết thúc
    ACTIVE --> CLOSED: Customer, Assigned Agent hoặc Admin kết thúc
    CLOSED --> [*]: Không thể gửi thêm tin nhắn (chỉ đọc / đánh giá / export)
```

## 7. Authentication Flow

```mermaid
flowchart TD
    A["Truy cập /store, /agent, /admin"] --> B{"Đã đăng nhập?"}
    B -- Không --> C["Redirect /login"]
    C --> D["POST /login (BCrypt verify)"]
    D -- Sai --> C
    D -- Đúng --> E["Tạo SUPPORTFLOW_SESSION (HttpOnly, SameSite=Lax)"]
    E --> F{"Kiểm tra Role"}
    F -- ROLE_ADMIN --> G["Redirect /admin"]
    F -- ROLE_AGENT --> H["Redirect /agent"]
    F -- ROLE_CUSTOMER --> I["Redirect /store"]
```

## 8. Phân định trách nhiệm

| Thành phần | Trách nhiệm |
|---|---|
| **REST API** | Auth, tạo hội thoại, nhận hỗ trợ (trả HTTP `409` nếu tranh chấp), đóng, đánh giá, phân trang lịch sử, đồng bộ tin nhắn bỏ lỡ, upload/tải ảnh có phân quyền, export `.txt`, admin stats. |
| **WebSocket / STOMP** | Truyền tin nhắn real-time, typing indicator (tạm thời), read receipt, thông báo sự kiện hội thoại, hàng đợi agent, online/offline presence. |
| **Database** | Lưu trữ bền vững người dùng, phân quyền, hội thoại, tin nhắn (UTC), đính kèm, mẫu trả lời nhanh, đánh giá. |
| **Message Broker** | Định tuyến STOMP message trong RAM tới đúng các session đã subscribe hợp lệ. |
