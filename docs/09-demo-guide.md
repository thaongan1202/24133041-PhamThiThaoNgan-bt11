# Hướng dẫn Demo ứng dụng SupportFlow

## Chuẩn bị trước khi demo
1. Chạy `./mvnw spring-boot:run` và đợi dòng `Started SupportFlowApplication`.
2. Mở **2 cửa sổ trình duyệt độc lập** (ví dụ: 1 cửa sổ thường + 1 cửa sổ Incognito/ẩn danh để không ghi đè cookie session):
   - Cửa sổ 1: Đăng nhập `customer2` / `customer123` → `/store`.
   - Cửa sổ 2: Đăng nhập `agent1` / `agent123` → `/agent`.
3. Mở thêm tab DevTools (`F12` → Network → WS) trên cửa sổ `agent1` để chứng minh kết nối WebSocket thật (`101 Switching Protocols` + STOMP frames).

## Các bước demo chính
1. Mở DevTools → Network → lọc `WS`, tải lại trang để quan sát kết nối `/ws` trả `101 Switching Protocols` cùng các frame `CONNECT`, `CONNECTED`, `SUBSCRIBE`.
2. Ở cửa sổ Customer, mở widget chat góc dưới phải, tạo yêu cầu: *"Kiểm tra tình trạng đơn hàng #DH1024"*. Cuộc hội thoại xuất hiện ngay bên hàng đợi Agent mà không cần reload trang.
3. Agent nhấn **Nhận hỗ trợ** → trạng thái chuyển `WAITING → ACTIVE`. Hai bên nhắn tin tiếng Việt + emoji qua lại, quan sát trạng thái `✓` → `✓✓` và typing indicator 3 chấm động.
4. Nhấn `F5` refresh cả hai bên → lịch sử tin nhắn vẫn được giữ nguyên từ cơ sở dữ liệu.

## Các tính năng nâng cao có thể kiểm tra thêm
5. Sử dụng **Mẫu trả lời nhanh** (Quick Replies) và **Xuất lịch sử (.txt)**.
6. Mở thêm cửa sổ thứ 3 đăng nhập `agent2` để kiểm tra cơ chế chống 2 nhân viên nhận trùng 1 cuộc hội thoại (`atomicAcceptConversation`).
7. Đăng nhập `admin` / `admin123` → `/admin` để xem thống kê thời gian thực từ DB (tổng hội thoại, chờ, đang xử lý, tin nhắn, nhân viên online, phản hồi đầu TB, đánh giá TB).
