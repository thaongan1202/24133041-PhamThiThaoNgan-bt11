# Bảo mật hệ thống SupportFlow (Security)

Các biện pháp bảo mật đã áp dụng theo **Spring Security** và **OWASP WebSocket Security Cheat Sheet**:

1. **Xác thực bắt buộc & Mã hóa mật khẩu:**
   - Mọi trang `/store`, `/agent`, `/admin`, `/api/**` (trừ `/api/auth/register`) và `/ws/**` đều yêu cầu đăng nhập.
   - Mật khẩu băm bằng **BCrypt** (`BCryptPasswordEncoder(10)`).
   - Cookie phiên `SUPPORTFLOW_SESSION` đặt `HttpOnly=true`, `SameSite=Lax` để giảm thiểu XSS và CSWSH.
2. **Không tin tưởng dữ liệu danh tính từ Client:**
   - Server luôn xác định người gửi từ `Principal` đã xác thực (`principal.getName()`), **bỏ qua** mọi `senderId` hay `role` từ client.
   - Tự đăng ký (`/api/auth/register`) luôn gán `ROLE_CUSTOMER`.
   - Admin không thể tự khóa tài khoản quản trị đang đăng nhập (`AdminRestController.setActive`).
   - Tài khoản bị khóa (`active=false`) bị từ chối gửi tin nhắn ngay cả khi còn phiên WebSocket cũ (`ConversationService.assertCanSendMessage`).
3. **Phân quyền ở cả REST lẫn STOMP frame (`WebSocketAuthChannelInterceptor`):**
   - `CONNECT`: Từ chối kết nối không có `Principal`.
   - `SUBSCRIBE`: Chỉ `ROLE_AGENT` / `ROLE_ADMIN` được đăng ký `/topic/agent.queue`; chặn đăng ký `/user/{other}/queue/...` hoặc kênh lạ.
   - `SEND`: Chỉ cho phép gửi tới `/app/**`.
4. **Cô lập dữ liệu cuộc hội thoại & che thông tin trên hàng đợi chung:**
   - Tin nhắn riêng tư chỉ gửi qua `convertAndSendToUser(username, "/queue/messages", dto)`.
   - `RealtimeNotificationService.sanitizeForQueue(...)` **ẩn `email`, `phone` và nội dung `lastMessagePreview`** khi phát thông báo `WAITING` lên `/topic/agent.queue`.
   - `CLOSED` của cuộc hội thoại đã có nhân viên phụ trách **không** được phát lại lên `/topic/agent.queue` (tránh lộ cho nhân viên khác).
   - `RealtimeNotificationService` sử dụng `TransactionSynchronizationManager.afterCommit()` để đảm bảo chỉ đẩy STOMP frame **sau khi DB transaction commit thành công**.
5. **Chống Cross-Site WebSocket Hijacking (CSWSH) & CSRF:**
   - Cấu hình `setAllowedOriginPatterns(app.websocket.allowed-origins)` thay vì `*` (đã kiểm chứng `Origin: https://evil.example.com` → `HTTP 403`).
   - Bật CSRF (`CookieCsrfTokenRepository.withHttpOnlyFalse()`) cho các request REST thay đổi dữ liệu.
6. **Chống XSS & Upload an toàn:**
   - Mọi nội dung tin nhắn trên frontend được render qua `SupportFlow.escapeHtml(...)`.
   - Upload ảnh kiểm tra quyền trước khi ghi file, xác minh **magic bytes** thật của JPEG/PNG/GIF/WEBP (chống giả mạo `Content-Type`), giới hạn `5MB`, đổi tên thành `UUID`, chống path traversal, và tự xóa file trên đĩa nếu lưu DB thất bại.
7. **Giới hạn tần suất gửi tin nhắn (Rate Limiting):**
   - `WebSocketRateLimiter` áp dụng sliding window tối đa `20` tin nhắn / `10` giây cho mỗi user.
8. **Hạn chế bảo mật còn tồn tại:**
   - Chạy local bằng HTTP / `ws://` (production cần bật HTTPS / `wss://`).
   - Khi admin khóa tài khoản đang online, phiên WebSocket cũ chưa bị force-disconnect ngay (chỉ bị chặn gửi tin nhắn mới).
   - Rate limiter lưu trong RAM đơn node (scale nhiều server cần chuyển sang Redis).
