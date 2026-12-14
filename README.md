# Football Booking API

REST API cho web đặt sân bóng đá: tìm sân, xem khung giờ trống, đặt sân, huỷ, đánh giá.
Có chatbot AI (Gemini qua Spring AI) hiểu câu tiếng Việt như "tối mai 7h có sân 5 người ở Cầu Giấy không" và tóm tắt đánh giá sân. Frontend React ở repo `football-booking-web`.

## Công nghệ

- Java 21, Spring Boot 4.2 (Web MVC, Data JPA, Security, Validation)
- PostgreSQL 16, Flyway (quản lý schema bằng migration)
- JWT (jjwt) cho đăng nhập không trạng thái
- Spring AI 2.1 + Google Gemini (tool calling)
- springdoc OpenAPI (Swagger UI)
- JUnit 5, Mockito

## Điểm kỹ thuật nổi bật

**Chống đặt trùng giờ kể cả khi nhiều người bấm đặt cùng lúc.** Bảng `bookings` có exclusion constraint:

```sql
CONSTRAINT no_overlapping_bookings EXCLUDE USING gist (
    field_id WITH =, tsrange(start_time, end_time) WITH &&
) WHERE (status <> 'CANCELLED')
```

Database từ chối mọi lượt đặt chồng giờ trên cùng một sân. Service kiểm tra trước để trả lỗi rõ ràng,
và bắt `DataIntegrityViolationException` để trả `409 Conflict` khi thua race condition.
Đã thử 10 request song song cho cùng một khung giờ: 1 thành công, 9 nhận 409.

**Chatbot AI không bao giờ tự đặt sân.** Gemini được cấp 4 công cụ (`BookingTools`): tìm sân trống,
xem giờ trống của một sân, đề xuất lượt đặt, xem lịch đặt của tôi. Công cụ đề xuất chỉ trả về một "proposal";
giao diện hiện nút Xác nhận và chính người dùng bấm, gọi API đặt sân bình thường. Công cụ được tạo mới cho
mỗi request và gắn với người đang đăng nhập, nên AI chỉ hành động thay đúng người đó.

## Chạy local

Cần Java 21 và PostgreSQL. Cách nhanh nhất nếu có Docker:

```bash
docker compose up -d        # khởi động PostgreSQL (user/pass/db: booking)
./mvnw spring-boot:run      # hoặc: mvn spring-boot:run
```

Nếu dùng PostgreSQL cài sẵn, tạo database rồi chạy:

```sql
CREATE USER booking WITH PASSWORD 'booking';
CREATE DATABASE booking OWNER booking;
```

Mở Swagger: http://localhost:8080/swagger-ui.html

Tài khoản demo (tự tạo khi database trống), mật khẩu `123456`:
- `player@demo.vn` (người chơi)
- `owner@demo.vn` (chủ sân)

Chatbot cần key Gemini miễn phí từ https://aistudio.google.com/apikey:

```bash
export GEMINI_API_KEY=your-key
```

Không có key thì app vẫn chạy, chỉ riêng chatbot và tóm tắt đánh giá trả lỗi 503.

Biến môi trường: `GEMINI_API_KEY`, `GEMINI_MODEL` (mặc định `gemini-2.5-flash`), `DB_URL`, `DB_USERNAME`, `DB_PASSWORD`, `JWT_SECRET`, `CORS_ORIGINS`, `SEED_DATA`.

## API chính

| Method | Path | Quyền | Mô tả |
|---|---|---|---|
| POST | `/api/auth/register` | công khai | Đăng ký (PLAYER hoặc OWNER) |
| POST | `/api/auth/login` | công khai | Đăng nhập, trả JWT |
| GET | `/api/users/me` | đăng nhập | Thông tin tài khoản |
| GET | `/api/fields?district=&type=&page=` | công khai | Tìm sân |
| GET | `/api/fields/{id}` | công khai | Chi tiết sân, điểm đánh giá |
| GET | `/api/fields/{id}/availability?date=2026-12-20` | công khai | Khung giờ trống trong ngày |
| GET | `/api/fields/mine` | OWNER | Danh sách sân của mình |
| POST/PUT | `/api/fields`, `/api/fields/{id}` | OWNER | Thêm, sửa sân |
| POST | `/api/bookings` | đăng nhập | Đặt sân (1 đến 3 giờ, giờ chẵn) |
| GET | `/api/bookings/me` | đăng nhập | Lịch sử đặt sân |
| GET | `/api/bookings/owner` | OWNER | Lượt đặt trên các sân của mình |
| PATCH | `/api/bookings/{id}/cancel` | người đặt, chủ sân | Huỷ lượt đặt |
| GET/POST | `/api/fields/{id}/reviews` | công khai / đã đá ở sân | Xem, viết đánh giá |
| GET | `/api/fields/{id}/reviews/summary` | công khai | AI tóm tắt đánh giá (từ 2 đánh giá) |
| POST | `/api/chat` | đăng nhập | Gửi tin nhắn cho chatbot |
| GET | `/api/chat/latest` | đăng nhập | Hội thoại gần nhất |

## Cấu trúc

Code chia theo tính năng (package-by-feature): `auth`, `user`, `field`, `booking`, `review`, `chat`, `common`, `config`.
Mỗi tính năng có Entity, Repository, Service, Controller và DTO riêng. Xem giải thích chi tiết ở [docs/GIAI_THICH.md](docs/GIAI_THICH.md).

## Test

```bash
mvn test
```
