# SupportFlow – Real-time Customer Support Live Chat System

[![CI Build & Test](https://github.com/thaongan1202/24133041-PhamThiThaoNgan-bt11/actions/workflows/ci.yml/badge.svg)](https://github.com/thaongan1202/24133041-PhamThiThaoNgan-bt11/actions)
![Java 21](https://img.shields.io/badge/Java-21%20LTS-007396?logo=openjdk)
![Spring Boot 3.5](https://img.shields.io/badge/Spring%20Boot-3.5.16-6DB33F?logo=springboot)
![WebSocket STOMP](https://img.shields.io/badge/Protocol-WebSocket%20%2B%20STOMP%201.2-4F46E5)

**SupportFlow** là hệ thống chat hỗ trợ khách hàng thời gian thực (**Real-time Customer Support System**) được xây dựng bằng **Spring Boot, WebSocket, STOMP, Spring Security, Spring Data JPA, Flyway** và giao diện hiện đại lấy cảm hứng từ Intercom / Linear.

> Dự án được thiết kế theo kiến trúc **Modular Monolith** sạch sẽ, dễ chạy trên macOS/Windows bằng 1 lệnh, đồng thời hỗ trợ Docker Compose + PostgreSQL 16 cho môi trường gần production.

---

## Ảnh chụp màn hình thực tế (Screenshots)

| Đăng nhập (Split SaaS UI) | Cửa hàng & Chat Widget |
|---|---|
| ![Login](docs/screenshots/01-login.png) | ![Customer Store & Widget](docs/screenshots/02-store-widget.png) |

| Agent Dashboard (Light Mode) | Agent Dashboard (Dark Mode) |
|---|---|
| ![Agent Dashboard](docs/screenshots/03-agent-dashboard.png) | ![Agent Dark Mode](docs/screenshots/04-agent-dark.png) |

| Admin Dashboard (Thống kê thực DB) | Responsive Mobile |
|---|---|
| ![Admin Dashboard](docs/screenshots/05-admin-dashboard.png) | ![Mobile Customer](docs/screenshots/06-mobile-customer.png) |

---

## Tính năng chính

### Khách hàng (`/store`)
- Website thương mại điện tử mẫu tích hợp **Floating Live Chat Widget** góc dưới bên phải.
- Bắt đầu cuộc hội thoại hỗ trợ (gắn chủ đề, mã đơn hàng, hoặc hỏi trực tiếp từ thẻ sản phẩm).
- Gửi/nhận tin nhắn **real-time qua WebSocket/STOMP** (tiếng Việt UTF-8, emoji picker, hình ảnh đính kèm).
- Hiển thị trạng thái kết nối, số nhân viên online, **typing indicator** và **read receipt** (`Đã lưu` / `Đã đọc`).
- Lịch sử phân trang, khôi phục khi refresh, tự đồng bộ tin nhắn bỏ lỡ khi reconnect.
- Đánh giá chất lượng hỗ trợ (1–5 sao) sau khi kết thúc cuộc hội thoại.

### Nhân viên hỗ trợ (`/agent`)
- Giao diện **3 cột**: Danh sách & bộ lọc hội thoại | Không gian chat | Thông tin khách hàng.
- Nhận cuộc hội thoại từ hàng đợi `WAITING` theo cơ chế **atomic update** (chống 2 nhân viên nhận trùng).
- **Mẫu trả lời nhanh** (Canned Responses), tìm kiếm, lọc theo trạng thái, đếm tin chưa đọc.
- Xuất lịch sử hội thoại ra file `.txt` UTF-8.
- Dark mode / Light mode.

### Quản trị viên (`/admin`)
- Dashboard thống kê **từ dữ liệu thật trong DB**: tổng hội thoại, đang chờ, đang xử lý, tổng tin nhắn, số nhân viên online, thời gian phản hồi đầu trung bình, điểm đánh giá trung bình.
- Tạo và khóa/mở khóa tài khoản nhân viên CSKH.

---

## Công nghệ sử dụng

| Tầng | Công nghệ |
|---|---|
| Backend | Java 21 LTS, Spring Boot `3.5.16`, Spring WebSocket + STOMP, Spring Security, Spring Data JPA, Bean Validation, Actuator |
| Frontend | Thymeleaf, HTML5, CSS3 (Custom SaaS Design System + Dark/Light Mode), Vanilla JS ES6+, `@stomp/stompjs@7.0.0` (bundled local) |
| Database | H2 file-based (mặc định local, bền vững qua restart), PostgreSQL 16 (`postgres` profile / Docker Compose), Flyway Migration |
| Testing | JUnit 5, Mockito, Spring Boot Test (unit, integration, concurrency race-condition, STOMP auth interceptor) |
| DevOps | Maven Wrapper (`mvnw` / `mvnw.cmd`), Multi-stage Dockerfile, Docker Compose, GitHub Actions CI |

---

## Kiến trúc & Luồng dữ liệu

Xem chi tiết và đầy đủ sơ đồ Mermaid (System Architecture, Use Case, ERD, Sequence Diagrams, Conversation State, Auth Flow) tại:
- [`docs/03-system-architecture.md`](docs/03-system-architecture.md)
- [`docs/04-database-design.md`](docs/04-database-design.md)
- [`docs/05-security.md`](docs/05-security.md)

---

## Chạy nhanh (Local – Không cần cài Docker hay Maven)

### macOS / Linux
```bash
./mvnw spring-boot:run
```

### Windows (PowerShell / CMD)
```powershell
.\mvnw.cmd spring-boot:run
```

Truy cập: **http://localhost:8080**

### Chạy bằng Docker Compose (PostgreSQL 16)
```bash
cp .env.example .env
docker compose up --build
```

---

## Tài khoản Demo

| Vai trò | Username | Password | Trang |
|---|---|---|---|
| Khách hàng 1 | `customer1` | `customer123` | `/store` |
| Khách hàng 2 | `customer2` | `customer123` | `/store` |
| Nhân viên CSKH 1 | `agent1` | `agent123` | `/agent` |
| Nhân viên CSKH 2 | `agent2` | `agent123` | `/agent` |
| Admin | `admin` | `admin123` | `/admin` |

> Dữ liệu demo chỉ được tạo khi `APP_SEED_DEMO_DATA=true` và không bao giờ nhân bản khi restart.

---

## Kiểm thử (Testing)

```bash
./mvnw clean test
```

Đã bao gồm (**17/17 PASS**):
- `WebSocketAuthChannelInterceptorTest` (8 tests): xác thực `CONNECT`, phân quyền `SUBSCRIBE /topic/agent.queue`, chặn nghe lén `/user/{other}/...`, chặn `SEND` ngoài `/app/**`.
- `WebSocketStompE2ETest` (4 tests):
  - Kết nối **WebSocket/STOMP thật qua TCP port ngẫu nhiên** (cookie session, che PII/preview trên `/topic/agent.queue`, delivery real-time `customer1 → agent1`, cô lập không gửi tới `customer2`, typing indicator, read receipt).
  - Chặn `customer1` subscribe `/topic/agent.queue` trên kết nối STOMP thật.
  - **Force-disconnect ngay WebSocket session cũ khi Admin khóa tài khoản** (`WebSocketSessionRegistry`).
  - **Multi-client load test**: 5 khách hàng đồng thời gửi 20 tin nhắn song song qua WebSocket → `agent1` nhận đủ **100%**, không mất, không trùng, không rò rỉ chéo.
- `PresenceServiceTest` (1 test): xử lý đa tab online/offline nguyên tử (`ConcurrentHashMap.compute`).
- `AttachmentServiceTest` (1 test): xác minh magic bytes ảnh thật (JPG/PNG/GIF/WEBP), từ chối HTML giả mạo.
- `SupportFlowIntegrationTest` (3 tests): vòng đời `WAITING → ACTIVE → CLOSED`, cô lập Customer A vs B, chống trùng `clientMessageId`, validation rỗng/quá dài, read receipt, tiếng Việt & emoji, **concurrency 2 agent cùng nhận 1 cuộc chat**, self-registration luôn gán `CUSTOMER`.

Chi tiết: [`docs/06-testing-report.md`](docs/06-testing-report.md).

---

## Cấu trúc tài liệu

- [`docs/01-websocket-research.md`](docs/01-websocket-research.md) – Nghiên cứu chuyên sâu WebSocket & STOMP
- [`docs/02-technology-comparison.md`](docs/02-technology-comparison.md) – So sánh Polling / Long Polling / SSE / WebSocket
- [`docs/03-system-architecture.md`](docs/03-system-architecture.md) – Kiến trúc & sơ đồ Mermaid
- [`docs/04-database-design.md`](docs/04-database-design.md) – ERD, index & concurrency control
- [`docs/05-security.md`](docs/05-security.md) – Bảo mật Spring Security & OWASP WebSocket
- [`docs/06-testing-report.md`](docs/06-testing-report.md) – Báo cáo kiểm thử thực tế
- [`docs/07-api-documentation.md`](docs/07-api-documentation.md) – REST API & STOMP destinations
- [`docs/08-installation-guide.md`](docs/08-installation-guide.md) – Cài đặt macOS/Windows/Docker
- [`docs/09-demo-guide.md`](docs/09-demo-guide.md) – Kịch bản demo 3 phút & 5 phút
- [`docs/10-oral-exam-questions.md`](docs/10-oral-exam-questions.md) – 32 câu hỏi vấn đáp ôn thi
- [`docs/references.md`](docs/references.md) – Tài liệu tham khảo chính thức

---

## Hạn chế hiện tại & Hướng phát triển

- Hiện sử dụng **Simple Broker** in-memory và `PresenceService` lưu trong RAM — phù hợp triển khai đơn server. Khi mở rộng nhiều server phía sau Load Balancer, cần chuyển sang **External STOMP Broker Relay** (RabbitMQ/ActiveMQ) và **Redis**.
- Môi trường local chạy `http://` / `ws://`; khi deploy production cần bật HTTPS / `wss://` qua reverse proxy (Nginx / Caddy).
