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

## 8. Chatbot AI hoạt động thế nào (tool calling)

LLM không tự truy cập database được. Ta "cấp" cho nó vài hàm Java có mô tả (`@Tool` trong `BookingTools`).
Một lượt chat:

1. `ChatService` gửi cho Gemini: system prompt (hôm nay là ngày nào, quy tắc), 20 tin nhắn gần nhất, câu hỏi mới, và mô tả các công cụ.
2. Gemini đọc "tối mai 7h có sân ở Cầu Giấy không", tự đổi thành `searchAvailableFields(date=2026-12-15, startHour=19, hours=1, district=Cầu Giấy)` và yêu cầu gọi hàm đó.
3. Spring AI chạy hàm Java thật, gửi kết quả JSON lại cho Gemini.
4. Gemini viết câu trả lời tiếng Việt từ dữ liệu thật. Bước 2 và 3 có thể lặp vài lần.

Vì sao AI chỉ "đề xuất" mà không tự đặt sân: LLM có thể hiểu sai ("thứ 7 này" thành thứ 7 tuần sau).
Hành động tốn tiền phải do người dùng xác nhận. Đây là nguyên tắc "human in the loop", rất hay bị hỏi khi phỏng vấn về AI.

Vì sao `BookingTools` không phải Spring bean mà `new` cho mỗi request: để gắn với người đang đăng nhập
và gom các đề xuất của riêng lượt chat đó, không lẫn giữa các người dùng.

Vì sao không mở transaction quanh lời gọi AI: gọi Gemini mất vài giây; giữ kết nối database trong lúc chờ
sẽ làm cạn connection pool khi nhiều người chat cùng lúc.

## Việc nên tự làm thêm để hiểu sâu

- Thêm API xoá mềm sân (`active = false`).
- Viết test cho `FieldService.availability`.
- Thêm công cụ `cancelBooking` cho chatbot, nhớ là cũng phải để người dùng xác nhận.
- Đọc log SQL (`spring.jpa.show-sql: true`) và tìm chỗ có N+1 query ở danh sách sân, rồi thử tối ưu.
