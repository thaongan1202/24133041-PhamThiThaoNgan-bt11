# Hướng dẫn cài đặt và chạy dự án (macOS M2 & Windows)

## 1. Yêu cầu môi trường
- **Java JDK 21** (Temurin / Oracle / Corretto)
- **Git**
- *(Tùy chọn)* **Docker Desktop** nếu muốn chạy kèm PostgreSQL 16.
- Không cần cài trước Maven vì repository đã tích hợp sẵn **Maven Wrapper** (`./mvnw` / `mvnw.cmd`).

## 2. Chạy nhanh trên macOS (MacBook M2/Intel)

```bash
git clone <URL_REPO_GITHUB>
cd spring-boot-websocket-livechat
chmod +x mvnw
./mvnw spring-boot:run
```

Hoặc build thành file `.jar` rồi chạy:

```bash
./mvnw -DskipTests package
java -jar target/supportflow-livechat-1.0.0.jar
```

Mở trình duyệt tại: **http://localhost:8080**

Dữ liệu mặc định lưu tại file H2 `./data/supportflow.mv.db` nên **không mất khi restart**.

## 3. Chạy nhanh trên Windows (PowerShell / CMD)

```powershell
git clone <URL_REPO_GITHUB>
cd spring-boot-websocket-livechat
.\mvnw.cmd spring-boot:run
```

## 4. Chạy bằng Docker Compose (PostgreSQL 16)

```bash
cp .env.example .env
docker compose up --build
```

Ứng dụng sẽ tự động:
1. Khởi động PostgreSQL 16 và đợi `healthcheck`.
2. Build JAR đa tầng (multi-stage build).
3. Chạy Flyway migration `V1__init_schema.sql`.
4. Seed dữ liệu demo và lắng nghe tại `http://localhost:8080`.

## 5. Tài khoản demo

| Vai trò | Tên đăng nhập | Mật khẩu | Trang sau đăng nhập |
|---|---|---|---|
| Khách hàng 1 | `customer1` | `customer123` | `/store` |
| Khách hàng 2 | `customer2` | `customer123` | `/store` |
| Nhân viên CSKH 1 | `agent1` | `agent123` | `/agent` |
| Nhân viên CSKH 2 | `agent2` | `agent123` | `/agent` |
| Quản trị viên | `admin` | `admin123` | `/admin` |

> Lưu ý: Mật khẩu trên chỉ là dữ liệu seed demo cho môi trường học tập/local. Tắt bằng `APP_SEED_DEMO_DATA=false` khi triển khai thực tế.
