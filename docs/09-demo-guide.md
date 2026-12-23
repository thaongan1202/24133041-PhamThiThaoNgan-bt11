# Hướng dẫn Demo & Kịch bản thuyết trình (3 phút & 5 phút)

## Chuẩn bị trước khi demo
1. Chạy `./mvnw spring-boot:run` và đợi dòng `Started SupportFlowApplication`.
2. Mở **2 cửa sổ trình duyệt độc lập** (ví dụ: 1 cửa sổ thường + 1 cửa sổ Incognito/ẩn danh để không ghi đè cookie session):
   - Cửa sổ 1: Đăng nhập `customer2` / `customer123` → `/store`.
   - Cửa sổ 2: Đăng nhập `agent1` / `agent123` → `/agent`.
3. Mở thêm tab DevTools (`F12` → Network → WS) trên cửa sổ `agent1` để chứng minh kết nối WebSocket thật (`101 Switching Protocols` + STOMP frames).

## Kịch bản Demo 3 phút (Tập trung yêu cầu gốc)
1. **(0:00 – 0:30)** Mở DevTools → WS, cho giảng viên thấy request `/ws` trả `101 Switching Protocols` và các frame `CONNECT`, `CONNECTED`, `SUBSCRIBE`.
2. **(0:30 – 1:15)** Ở cửa sổ Customer, mở widget chat góc dưới phải, tạo yêu cầu: *"Kiểm tra tình trạng đơn hàng #DH1024"*. Cho thấy bên Agent **tự nhảy vào hàng đợi real-time không cần F5**.
3. **(1:15 – 2:15)** Agent nhấn **Nhận hỗ trợ** → trạng thái đổi `WAITING → ACTIVE`. Hai bên nhắn tin tiếng Việt + emoji qua lại, chỉ rõ trạng thái `Đã lưu` → `Đã đọc` và dòng `... đang nhập...`.
4. **(2:15 – 3:00)** Nhấn `F5` refresh cả hai bên → tin nhắn vẫn còn nguyên vì được lưu vào DB trước khi đẩy WebSocket.

## Kịch bản Demo 5 phút (Điểm nhấn nâng cao)
Thực hiện 4 bước trên và bổ sung:
5. **(3:00 – 3:45)** Demo **Mẫu trả lời nhanh** (Canned Responses) và **Xuất lịch sử (.txt)**.
6. **(3:45 – 4:20)** Mở tab thứ 3 đăng nhập `agent2` (hoặc trình bày test `twoAgentsAcceptingSameConversationOnlyOneSucceeds`): giải thích atomic SQL update chống 2 nhân viên nhận trùng 1 khách hàng.
7. **(4:20 – 5:00)** Đăng nhập `admin` / `admin123` → `/admin` cho xem thống kê thực tế (tổng hội thoại, chờ, đang xử lý, tin nhắn, nhân viên online, phản hồi đầu TB, đánh giá TB).
