# Thiết kế cơ sở dữ liệu (Database Design)

Migration được quản lý tự động bằng **Flyway** tại [`V1__init_schema.sql`](../src/main/resources/db/migration/V1__init_schema.sql), tương thích cả **H2 (MODE=PostgreSQL)** và **PostgreSQL 16**.

## 1. Entity Relationship Diagram (ERD)

```mermaid
erDiagram
    roles ||--o{ user_roles : "has"
    users ||--o{ user_roles : "assigned"
    users ||--o{ conversations : "customer_id"
    users ||--o{ conversations : "agent_id"
    conversations ||--o{ messages : "contains"
    users ||--o{ messages : "sender_id"
    messages ||--o| attachments : "has_image"
    conversations ||--o| ratings : "rated_by"

    roles {
        bigint id PK
        varchar name UK
    }
    users {
        bigint id PK
        varchar username UK
        varchar email UK
        varchar password_hash
        varchar full_name
        varchar avatar_color
        varchar phone
        boolean active
        timestamp created_at
        timestamp last_seen_at
    }
    conversations {
        bigint id PK
        bigint customer_id FK
        bigint agent_id FK
        varchar subject
        varchar order_code
        varchar status
        varchar last_message_preview
        timestamp last_message_at
        int unread_customer_count
        int unread_agent_count
        timestamp first_agent_reply_at
        timestamp accepted_at
        timestamp closed_at
        bigint version
    }
    messages {
        bigint id PK
        bigint conversation_id FK
        bigint sender_id FK
        varchar client_message_id
        text content
        varchar message_type
        varchar status
        timestamp created_at
        timestamp read_at
    }
    attachments {
        bigint id PK
        bigint message_id FK
        varchar original_filename
        varchar stored_filename UK
        varchar content_type
        bigint file_size
        timestamp created_at
    }
    quick_replies {
        bigint id PK
        varchar shortcut UK
        varchar title
        text content
        varchar category
        boolean active
    }
    ratings {
        bigint id PK
        bigint conversation_id FK
        bigint customer_id FK
        bigint agent_id FK
        int score
        varchar comment
        timestamp created_at
    }
```

## 2. Xử lý Concurrency & Toàn vẹn dữ liệu

1. **Chống hai Agent cùng nhận một cuộc hội thoại (Atomic Conditional Update):**
   ```sql
   UPDATE conversations
   SET agent_id = :agentId, status = 'ACTIVE', accepted_at = :acceptedAt, version = version + 1
   WHERE id = :conversationId AND status = 'WAITING' AND agent_id IS NULL
   ```
   Cơ sở dữ liệu bảo đảm chỉ **1** transaction cập nhật được `1` dòng; transaction đến sau nhận kết quả `0` dòng và service ném `ConflictException` (`HTTP 409`).
2. **Chống lưu trùng tin nhắn (Idempotency):** Ràng buộc `UNIQUE (conversation_id, client_message_id)` (`uk_messages_client_id`).
3. **Không lưu Typing vào Database:** Trạng thái "đang nhập" là ephemeral event, đi thẳng qua WebSocket để tránh ghi DB vô ích.
4. **Chuẩn hóa múi giờ:** Hibernate lưu toàn bộ `Instant` theo **UTC** (`jdbc.time_zone: UTC`). Frontend (`common.js`) định dạng theo `Asia/Ho_Chi_Minh`.
5. **Tránh N+1 Query:** Các truy vấn danh sách dùng `@EntityGraph(attributePaths = {"customer", "agent"})` và `{"sender", "attachment"}`.

## 3. Chiến lược Index

- `idx_conversations_status_last_msg (status, last_message_at DESC)`: Tối ưu sắp xếp hàng đợi và dashboard.
- `idx_conversations_customer (customer_id, created_at DESC)`: Tối ưu tải danh sách hội thoại của khách hàng.
- `idx_conversations_agent_status (agent_id, status, last_message_at DESC)`: Tối ưu lọc hội thoại theo nhân viên.
- `idx_messages_conversation_created (conversation_id, created_at DESC, id DESC)`: Tối ưu phân trang lịch sử tin nhắn.
- `idx_messages_unread (conversation_id, status, sender_id)`: Tối ưu cập nhật biên nhận đã đọc (`READ`).
