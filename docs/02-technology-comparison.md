# So sánh các công nghệ giao tiếp thời gian thực (Real-time Web)

Tài liệu so sánh 4 kỹ thuật phổ biến để xây dựng ứng dụng hỗ trợ khách hàng trực tuyến và giải thích lý do **SupportFlow** lựa chọn **WebSocket + STOMP**.

## Bảng so sánh tổng quan

| Tiêu chí | HTTP Short Polling | HTTP Long Polling | Server-Sent Events (SSE) | WebSocket (RFC 6455) |
|---|---|---|---|---|
| **Chiều giao tiếp** | Client → Server (hỏi định kỳ) | Client → Server (treo chờ) | **1 chiều** Server → Client | **2 chiều (Full-duplex)** |
| **Giao thức** | HTTP/HTTPS | HTTP/HTTPS | HTTP/HTTPS (`text/event-stream`) | `ws://` / `wss://` (upgrade từ HTTP/1.1) |
| **Độ trễ** | Cao (phụ thuộc chu kỳ poll) | Trung bình–Thấp | Thấp | **Rất thấp** |
| **Overhead header** | Rất cao (lặp lại mỗi request) | Cao (mỗi lần nhận phải mở lại) | Thấp | **Rất thấp** (2–14 byte frame header) |
| **Dữ liệu hỗ trợ** | Text / Binary | Text / Binary | Chỉ Text UTF-8 | **Text & Binary** |
| **Tự động reconnect** | Tự viết vòng lặp | Tự viết | **Tích hợp sẵn (`EventSource`)** | Tự triển khai (`@stomp/stompjs`) |
| **HTTP/2 multiplexing** | Có | Có | Có | Không (chạy riêng sau upgrade) |
| **Phù hợp cho Live Chat** | Kém | Chấp nhận được nhưng tốn tài nguyên | Thiếu chiều Client → Server | **Tốt nhất** |

## Lý do lựa chọn của SupportFlow

1. **WebSocket + STOMP** cho phép khách hàng và nhân viên gửi tin nhắn, tín hiệu đang nhập (*typing*), và biên nhận đã đọc (*read receipt*) hai chiều tức thời trên cùng một kết nối TCP.
2. **Kết hợp REST API có chủ đích** (Hybrid architecture):
   - **REST API** dùng cho thao tác cần mã trạng thái HTTP rõ ràng, transaction/concurrency response (`409 Conflict` khi hai agent cùng nhận 1 cuộc chat), phân trang lịch sử, upload hình ảnh `multipart/form-data`, export file `.txt`, đăng ký tài khoản, và thống kê Admin.
   - **WebSocket/STOMP** dùng cho truyền tin real-time, typing indicator, read receipt, thông báo hàng đợi và trạng thái online/offline.
3. **Database (H2 / PostgreSQL)** là nguồn chân lý (source of truth) duy nhất lưu trữ lâu dài — WebSocket chỉ là kênh vận chuyển real-time.
