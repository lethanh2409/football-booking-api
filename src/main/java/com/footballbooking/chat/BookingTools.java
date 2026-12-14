package com.footballbooking.chat;

import com.footballbooking.auth.AuthUser;
import com.footballbooking.booking.BookingService;
import com.footballbooking.booking.BookingDtos.BookingResponse;
import com.footballbooking.chat.ChatDtos.BookingProposal;
import com.footballbooking.field.Field;
import com.footballbooking.field.FieldDtos.TimeSlot;
import com.footballbooking.field.FieldService;
import com.footballbooking.field.FieldType;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;

/**
 * Functions the AI model may call. A new instance is created for every chat request,
 * bound to the logged-in user, so the model can only act as that user.
 *
 * <p>The model can search and propose, but never book: {@link #proposeBooking} only
 * records a proposal that the UI shows with a confirm button.
 */
public class BookingTools {

    private static final int MAX_HOURS = 3;

    private final FieldService fieldService;
    private final BookingService bookingService;
    private final AuthUser currentUser;
    private final Clock clock;
    private final List<BookingProposal> proposals = new ArrayList<>();

    public BookingTools(FieldService fieldService, BookingService bookingService, AuthUser currentUser, Clock clock) {
        this.fieldService = fieldService;
        this.bookingService = bookingService;
        this.currentUser = currentUser;
        this.clock = clock;
    }

    public record AvailableField(Long fieldId, String name, String address, String district, FieldType fieldType,
                                 BigDecimal pricePerHour, BigDecimal totalPrice) {
    }

    public record MyBooking(Long bookingId, String fieldName, LocalDateTime startTime, LocalDateTime endTime,
                            BigDecimal totalPrice, String status) {
    }

    @Tool(description = "Tìm các sân còn trống trong một khung giờ. Trả về danh sách sân kèm giá. "
            + "Danh sách rỗng nghĩa là không còn sân nào trống.")
    public Object searchAvailableFields(
            @ToolParam(description = "Ngày, định dạng yyyy-MM-dd") String date,
            @ToolParam(description = "Giờ bắt đầu, số nguyên 0-23, ví dụ 19") int startHour,
            @ToolParam(description = "Số giờ muốn đá, 1 đến 3") int hours,
            @ToolParam(description = "Tên quận, ví dụ Cầu Giấy. Bỏ trống nếu không quan tâm", required = false)
            String district,
            @ToolParam(description = "Loại sân: FIVE_A_SIDE, SEVEN_A_SIDE hoặc ELEVEN_A_SIDE. Bỏ trống nếu không quan tâm",
                    required = false)
            FieldType fieldType) {
        LocalDateTime start;
        try {
            start = startOf(date, startHour, hours);
        } catch (IllegalArgumentException e) {
            return e.getMessage();
        }
        return fieldService.findAvailable(district, fieldType, start, hours).stream()
                .map(f -> new AvailableField(f.getId(), f.getName(), f.getAddress(), f.getDistrict(), f.getFieldType(),
                        f.getPricePerHour(), f.getPricePerHour().multiply(BigDecimal.valueOf(hours))))
                .toList();
    }

    @Tool(description = "Xem các giờ bắt đầu còn trống của một sân trong một ngày")
    public Object getFreeHours(
            @ToolParam(description = "Mã sân (fieldId)") Long fieldId,
            @ToolParam(description = "Ngày, định dạng yyyy-MM-dd") String date) {
        try {
            return fieldService.availability(fieldId, LocalDate.parse(date)).stream()
                    .filter(TimeSlot::available)
                    .map(s -> s.start().getHour())
                    .toList();
        } catch (DateTimeParseException e) {
            return "Ngày không hợp lệ, cần định dạng yyyy-MM-dd";
        } catch (RuntimeException e) {
            return e.getMessage();
        }
    }

    @Tool(description = "Đề xuất một lượt đặt sân cho người dùng. Hệ thống sẽ hiện nút Xác nhận để người dùng tự bấm. "
            + "Gọi khi người dùng đã chọn được sân, ngày, giờ và số giờ. Công cụ này KHÔNG tự đặt sân.")
    public String proposeBooking(
            @ToolParam(description = "Mã sân (fieldId)") Long fieldId,
            @ToolParam(description = "Ngày, định dạng yyyy-MM-dd") String date,
            @ToolParam(description = "Giờ bắt đầu, số nguyên 0-23") int startHour,
            @ToolParam(description = "Số giờ, 1 đến 3") int hours) {
        try {
            LocalDateTime start = startOf(date, startHour, hours);
            Field field = fieldService.getEntity(fieldId);
            boolean free = fieldService.findAvailable(null, field.getFieldType(), start, hours).stream()
                    .anyMatch(f -> f.getId().equals(fieldId));
            if (!free) {
                return "Sân này không còn trống hoặc không mở cửa vào khung giờ đó";
            }
            proposals.add(new BookingProposal(field.getId(), field.getName(), field.getAddress(), start, hours,
                    field.getPricePerHour().multiply(BigDecimal.valueOf(hours))));
            return "Đã hiển thị nút Xác nhận đặt sân cho người dùng. Hãy nhắc họ bấm nút để hoàn tất.";
        } catch (RuntimeException e) {
            return e.getMessage();
        }
    }

    @Tool(description = "Liệt kê các lượt đặt sân của người dùng hiện tại")
    public List<MyBooking> myBookings() {
        return bookingService.myBookings(currentUser).stream()
                .map((BookingResponse b) -> new MyBooking(b.id(), b.fieldName(), b.startTime(), b.endTime(),
                        b.totalPrice(), b.status().name()))
                .toList();
    }

    public List<BookingProposal> proposals() {
        return List.copyOf(proposals);
    }

    private LocalDateTime startOf(String date, int startHour, int hours) {
        if (hours < 1 || hours > MAX_HOURS) {
            throw new IllegalArgumentException("Chỉ đặt được từ 1 đến 3 giờ");
        }
        if (startHour < 0 || startHour > 23) {
            throw new IllegalArgumentException("Giờ bắt đầu phải từ 0 đến 23");
        }
        LocalDateTime start;
        try {
            start = LocalDate.parse(date).atTime(startHour, 0);
        } catch (DateTimeParseException e) {
            throw new IllegalArgumentException("Ngày không hợp lệ, cần định dạng yyyy-MM-dd");
        }
        if (!start.isAfter(LocalDateTime.now(clock))) {
            throw new IllegalArgumentException("Thời điểm này đã qua");
        }
        return start;
    }
}
