# BÁO CÁO NGHIÊN CỨU & TRIỂN KHAI: SUPPORTFLOW
## Hệ thống Chat Hỗ trợ Khách hàng Thời gian thực với Spring Boot & WebSocket

*(Bản dành cho GitHub – đã ẩn thông tin cá nhân)*

---

## Mục lục
- Chương 1. Tổng quan đề tài
- Chương 2. Cơ sở lý thuyết WebSocket & STOMP
- Chương 3. Phân tích yêu cầu hệ thống
- Chương 4. Thiết kế kiến trúc và cơ sở dữ liệu
- Chương 5. Triển khai WebSocket với Spring Boot
- Chương 6. Xây dựng chức năng chat hỗ trợ khách hàng
- Chương 7. Bảo mật và xử lý các tình huống đặc biệt
- Chương 8. Kiểm thử và đánh giá kết quả
- Chương 9. Kết luận và hướng phát triển
- Tài liệu tham khảo

---

## Chương 1. Tổng quan đề tài
Đề bài yêu cầu tìm hiểu cơ chế hoạt động của **WebSocket** và vận dụng **WebSocket + Spring Boot** xây dựng chức năng **chat hỗ trợ khách hàng**. Dự án **SupportFlow** mở rộng thành một hệ thống SaaS hoàn chỉnh gồm giao diện Khách hàng (floating chat widget), giao diện Nhân viên CSKH (3 cột), và giao diện Quản trị viên (thống kê thực từ DB).

## Chương 2. Cơ sở lý thuyết WebSocket & STOMP
Xem phân tích đầy đủ tại [`../01-websocket-research.md`](../01-websocket-research.md) và bảng so sánh công nghệ tại [`../02-technology-comparison.md`](../02-technology-comparison.md).

## Chương 3. Phân tích yêu cầu hệ thống
- **P0 (Cốt lõi):** Đăng nhập/đăng xuất phân quyền (BCrypt), Customer Widget, Agent Dashboard, chat hai chiều real-time qua WebSocket/STOMP, lưu DB bền vững, vòng đời `WAITING → ACTIVE → CLOSED` chống race condition.
- **P1 (Nâng cao):** Typing indicator, online/offline presence đa tab, unread count, read receipt, auto-reconnect + heartbeat + đồng bộ tin bị bỏ lỡ, chống trùng `clientMessageId`, phân trang, tìm kiếm, quick replies, dark/light mode.
- **P2 (Mở rộng):** Đăng ký khách hàng, emoji picker, upload ảnh có validation, đánh giá sau khi đóng, Admin Dashboard thống kê thực, export `.txt`.

## Chương 4. Thiết kế kiến trúc và cơ sở dữ liệu
Kiến trúc Modular Monolith và sơ đồ ERD, Sequence, State được trình bày tại [`../03-system-architecture.md`](../03-system-architecture.md) và [`../04-database-design.md`](../04-database-design.md).

## Chương 5. Triển khai WebSocket với Spring Boot
- `WebSocketConfig`: đăng ký endpoint `/ws`, prefix `/app`, user prefix `/user`, Simple Broker `/topic`, `/queue`, heartbeat `10000ms`.
- `WebSocketAuthChannelInterceptor`: bảo vệ `CONNECT`, `SUBSCRIBE`, `SEND`.
- `ChatWebSocketController`: xử lý `/app/chat.send`, `/app/chat.typing`, `/app/chat.read`.
- `RealtimeNotificationService`: định tuyến tin riêng tư qua `SimpMessagingTemplate.convertAndSendToUser`.

## Chương 6. Xây dựng chức năng chat hỗ trợ khách hàng
- Frontend sử dụng `@stomp/stompjs@7.0.0` (bundled local), tự động chọn `ws://`/`wss://`, render an toàn bằng `escapeHtml`, và hỗ trợ đầy đủ tiếng Việt (`Asia/Ho_Chi_Minh`).

## Chương 7. Bảo mật và xử lý các tình huống đặc biệt
Xem chi tiết tại [`../05-security.md`](../05-security.md).

## Chương 8. Kiểm thử và đánh giá kết quả
Xem bảng kết quả kiểm thử thực tế tại [`../06-testing-report.md`](../06-testing-report.md).

## Chương 9. Kết luận và hướng phát triển
Hệ thống đã hoàn thiện đầy đủ chức năng cốt lõi và nâng cao trên nền WebSocket/STOMP thực sự. Hướng phát triển: tích hợp RabbitMQ External STOMP Broker Relay, Redis Presence/Rate Limiter, HTTPS/WSS và kiểm tra magic bytes cho file upload.

## Tài liệu tham khảo
Xem [`../references.md`](../references.md).
