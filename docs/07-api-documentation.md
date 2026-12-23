# Tài liệu API & STOMP Destination (SupportFlow)

## 1. REST API Endpoints

Tất cả request thay đổi dữ liệu (`POST`, `PATCH`, `DELETE`) yêu cầu header `X-XSRF-TOKEN` (tự động đọc từ cookie `XSRF-TOKEN` bởi `SupportFlow.apiFetch`).

### Authentication & Presence
| Method | Path | Quyền | Mô tả |
|---|---|---|---|
| `POST` | `/api/auth/register` | Public | Tự đăng ký tài khoản khách hàng (luôn gán `ROLE_CUSTOMER`). |
| `GET` | `/api/auth/me` | Authenticated | Lấy thông tin tài khoản hiện tại & số nhân viên online. |
| `GET` | `/api/auth/presence` | Authenticated | Lấy snapshot danh sách username đang online & `onlineAgentCount`. |

### Conversations
| Method | Path | Quyền | Mô tả |
|---|---|---|---|
| `GET` | `/api/conversations?status=&search=` | Authenticated | Danh sách cuộc hội thoại (Customer: của mình; Agent: WAITING + được giao; Admin: tất cả). |
| `POST` | `/api/conversations` | CUSTOMER/ADMIN | Tạo cuộc hội thoại `WAITING` kèm tin nhắn đầu tiên. |
| `GET` | `/api/conversations/{id}` | Owner/Assigned/Admin | Chi tiết cuộc hội thoại. |
| `POST` | `/api/conversations/{id}/accept` | AGENT/ADMIN | Nhận hỗ trợ atomically (`WAITING → ACTIVE`). Trả `409 Conflict` nếu nhân viên khác đã nhận trước. |
| `POST` | `/api/conversations/{id}/close` | Owner/Assigned/Admin | Kết thúc cuộc hội thoại (`→ CLOSED`). |
| `POST` | `/api/conversations/{id}/rating` | Customer Owner | Gửi đánh giá 1–5 sao sau khi đóng. |
| `GET` | `/api/conversations/{id}/export` | Owner/Assigned/Admin | Xuất lịch sử chat thành file `.txt` UTF-8. |

### Messages & Attachments
| Method | Path | Quyền | Mô tả |
|---|---|---|---|
| `GET` | `/api/conversations/{id}/messages?page=0&size=30` | Owner/Assigned/Admin | Phân trang lịch sử tin nhắn (trả về theo thứ tự thời gian tăng dần). |
| `GET` | `/api/conversations/{id}/messages/missed?afterId=` | Owner/Assigned/Admin | Đồng bộ tin nhắn bị bỏ lỡ sau khi reconnect. |
| `POST` | `/api/conversations/{id}/messages/read` | Owner/Assigned/Admin | Đánh dấu tin nhắn đối phương là `READ`. |
| `POST` | `/api/conversations/{id}/attachments` | Owner/Assigned/Admin | Upload ảnh (JPG/PNG/WEBP/GIF, ≤ 5MB) và gửi tin nhắn `IMAGE`. |
| `GET` | `/api/attachments/{storedFilename}` | Owner/Assigned/Admin | Tải ảnh đính kèm (kiểm tra quyền sở hữu hội thoại). |

### Quick Replies & Admin
| Method | Path | Quyền | Mô tả |
|---|---|---|---|
| `GET` | `/api/quick-replies` | AGENT/ADMIN | Danh sách mẫu trả lời nhanh. |
| `GET` | `/api/admin/stats` | ADMIN | Thống kê thực từ DB (tổng hội thoại, chờ, đang xử lý, tin nhắn, online agents, phản hồi đầu TB, đánh giá TB). |
| `GET` | `/api/admin/agents` | ADMIN | Danh sách nhân viên CSKH. |
| `POST` | `/api/admin/agents` | ADMIN | Tạo tài khoản nhân viên mới. |
| `GET` | `/api/admin/customers` | ADMIN | Danh sách khách hàng. |
| `PATCH` | `/api/admin/users/{id}/active` | ADMIN | Khóa / mở khóa tài khoản. |

---

## 2. WebSocket / STOMP Destinations

- **Endpoint:** `ws://localhost:8080/ws` (hoặc `wss://` khi chạy HTTPS)
- **Protocol:** STOMP 1.2 over native WebSocket (`heartbeat: 10000ms, 10000ms`)

### Client → Server (`/app/**`)
| Destination | Payload JSON | Mô tả |
|---|---|---|
| `/app/chat.send` | `{ conversationId, content, clientMessageId }` | Lưu tin nhắn vào DB (idempotent), sau đó gửi riêng tới Customer & Assigned Agent. |
| `/app/chat.typing` | `{ conversationId, typing }` | Gửi tín hiệu đang nhập (ephemeral, không lưu DB). |
| `/app/chat.read` | `{ conversationId }` | Đánh dấu đã đọc và đẩy biên nhận `READ` cho người gửi. |

### Server → Client Subscriptions
| Destination | Quyền Subscribe | Dữ liệu |
|---|---|---|
| `/user/queue/messages` | Authenticated (riêng user) | `MessageDto` mới hoặc xác nhận đã lưu. |
| `/user/queue/typing` | Authenticated (riêng user) | `TypingEvent`. |
| `/user/queue/receipts` | Authenticated (riêng user) | `ReadReceiptEvent`. |
| `/user/queue/conversations` | Authenticated (riêng user) | `ConversationEvent` (`CREATED`, `ACCEPTED`, `CLOSED`, `UPDATED`). |
| `/user/queue/errors` | Authenticated (riêng user) | `ApiError` (lỗi validate, rate-limit, quyền truy cập). |
| `/topic/agent.queue` | **Chỉ `ROLE_AGENT` / `ROLE_ADMIN`** | Sự kiện hàng đợi `WAITING` / đã được nhận. |
| `/topic/presence` | Authenticated | `PresenceEvent` (`onlineAgentCount`, `onlineUsernames`). |
