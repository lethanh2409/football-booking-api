# Giải thích code (để tự nắm và trả lời phỏng vấn)

## 1. Một request đi qua những đâu

`POST /api/bookings` đi qua:

1. **JwtAuthFilter** đọc header `Authorization: Bearer <token>`, kiểm tra chữ ký JWT, rồi đánh dấu user đã đăng nhập.
2. **SecurityConfig** quyết định đường dẫn nào cần đăng nhập, đường dẫn nào cần role OWNER.
3. **BookingController** nhận JSON, `@Valid` kiểm tra dữ liệu (ví dụ `hours` từ 1 đến 3).
4. **BookingService** chứa toàn bộ logic nghiệp vụ: giờ chẵn, trong giờ mở cửa, không ở quá khứ, không trùng.
5. **BookingRepository** (Spring Data JPA) nói chuyện với PostgreSQL.
6. Lỗi ném ra ở bất kỳ đâu được **GlobalExceptionHandler** chuyển thành JSON thống nhất `{status, message, errors}`.

Quy tắc: Controller mỏng, Service dày. Controller không chứa logic, chỉ nhận và trả dữ liệu.

## 2. Vì sao dùng DTO (record) thay vì trả thẳng Entity

- Không lộ dữ liệu nhạy cảm (ví dụ `passwordHash`).
- Tránh lỗi lazy loading và vòng lặp JSON giữa các quan hệ JPA.
- API ổn định dù đổi cấu trúc bảng.

## 3. JWT hoạt động thế nào

Đăng nhập đúng thì server ký một token chứa email, id, role và thời hạn bằng khoá bí mật.
Client gửi token này ở mỗi request. Server chỉ cần kiểm tra chữ ký, không cần lưu session (stateless),
nên dễ chạy nhiều instance. Nhược điểm: không thu hồi token ngay được, nên để thời hạn ngắn.
Mật khẩu lưu bằng BCrypt (băm có salt), không bao giờ lưu mật khẩu gốc.

## 4. Chống đặt trùng giờ (câu hỏi phỏng vấn hay gặp nhất)

Chỉ kiểm tra "đã có ai đặt chưa" rồi mới insert là **chưa đủ**: hai request đến cùng lúc đều thấy
"chưa ai đặt" và đều insert được. Đây là race condition.

Các cách giải quyết, và vì sao chọn cách 3:

1. `synchronized` trong Java: chỉ đúng khi chạy 1 server, chạy 2 instance là hỏng.
2. Khoá bi quan `SELECT ... FOR UPDATE`: khoá được hàng đã có, nhưng không khoá được "khoảng trống" chưa có hàng nào.
3. **Exclusion constraint của PostgreSQL**: database tự đảm bảo không có hai khoảng thời gian chồng nhau
   trên cùng sân. Đúng với mọi số lượng server, không cần khoá thủ công.

Service vẫn kiểm tra trước để trả câu báo lỗi dễ hiểu, và bắt `DataIntegrityViolationException`
khi thua race để trả 409.

## 5. Vì sao dùng Flyway

Schema được tạo bằng file SQL có đánh số (`V1__init_schema.sql`). Mọi máy, mọi môi trường chạy
cùng các bước đó, có lịch sử thay đổi. Hibernate để `ddl-auto: validate`: chỉ kiểm tra Entity khớp bảng,
không tự sửa bảng.

## 6. Vì sao inject `Clock`

Code dùng `LocalDateTime.now(clock)` thay vì `LocalDateTime.now()`. Trong test ta "đóng băng" thời gian
ở một thời điểm cố định nên test không phụ thuộc vào ngày chạy.

## 7. Khung giờ trống

Không có bảng khung giờ riêng. Từ giờ mở cửa và đóng cửa của sân, service chia ra các slot 1 tiếng,
rồi đánh dấu slot nào bị lượt đặt (chưa huỷ) chồng lên. Ít dữ liệu hơn, không phải sinh slot trước.

## Việc nên tự làm thêm để hiểu sâu

- Thêm API xoá mềm sân (`active = false`).
- Viết test cho `FieldService.availability`.
- Đọc log SQL (`spring.jpa.show-sql: true`) và tìm chỗ có N+1 query ở danh sách sân, rồi thử tối ưu.
