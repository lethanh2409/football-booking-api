package com.footballbooking.booking;

import com.footballbooking.auth.AuthUser;
import com.footballbooking.booking.BookingDtos.BookingResponse;
import com.footballbooking.booking.BookingDtos.CreateBookingRequest;
import com.footballbooking.common.BadRequestException;
import com.footballbooking.common.ConflictException;
import com.footballbooking.common.ForbiddenException;
import com.footballbooking.common.NotFoundException;
import com.footballbooking.field.Field;
import com.footballbooking.field.FieldService;
import com.footballbooking.user.Role;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class BookingService {

    private final BookingRepository bookingRepository;
    private final FieldService fieldService;
    private final Clock clock;

    /**
     * Books a field. Double booking is prevented at two levels:
     * <ol>
     *   <li>a quick check here, so the user gets a clear message in the normal case;</li>
     *   <li>the database exclusion constraint {@code no_overlapping_bookings}, which still
     *       holds when two requests pass step 1 at the same moment (race condition).</li>
     * </ol>
     */
    @Transactional
    public BookingResponse create(CreateBookingRequest request, AuthUser currentUser) {
        Field field = fieldService.getEntity(request.fieldId());
        LocalDateTime start = request.startTime();
        LocalDateTime end = start.plusHours(request.hours());
        validateTime(field, start, end);

        if (!bookingRepository.findActiveInRange(field.getId(), start, end).isEmpty()) {
            throw new ConflictException("Khung giờ này đã có người đặt");
        }

        Booking booking = new Booking();
        booking.setField(field);
        booking.setUser(currentUser.user());
        booking.setStartTime(start);
        booking.setEndTime(end);
        booking.setTotalPrice(field.getPricePerHour().multiply(BigDecimal.valueOf(request.hours())));
        booking.setStatus(BookingStatus.CONFIRMED);
        booking.setNote(request.note());
        try {
            bookingRepository.saveAndFlush(booking);
        } catch (DataIntegrityViolationException e) {
            throw new ConflictException("Khung giờ này vừa có người khác đặt");
        }
        return BookingResponse.from(booking);
    }

    @Transactional(readOnly = true)
    public List<BookingResponse> myBookings(AuthUser currentUser) {
        return bookingRepository.findByUserIdWithField(currentUser.id()).stream()
                .map(BookingResponse::from).toList();
    }

    /** All bookings on fields owned by the current user (for the owner dashboard). */
    @Transactional(readOnly = true)
    public List<BookingResponse> ownerBookings(AuthUser owner) {
        return bookingRepository.findByFieldOwner(owner.id()).stream()
                .map(BookingResponse::from).toList();
    }

    @Transactional
    public BookingResponse cancel(Long bookingId, AuthUser currentUser) {
        Booking booking = bookingRepository.findById(bookingId)
                .orElseThrow(() -> new NotFoundException("Không tìm thấy lượt đặt #" + bookingId));
        boolean isBooker = booking.getUser().getId().equals(currentUser.id());
        boolean isFieldOwner = booking.getField().getOwner().getId().equals(currentUser.id());
        boolean isAdmin = currentUser.user().getRole() == Role.ADMIN;
        if (!isBooker && !isFieldOwner && !isAdmin) {
            throw new ForbiddenException("Bạn không thể huỷ lượt đặt này");
        }
        if (booking.getStatus() == BookingStatus.CANCELLED) {
            throw new BadRequestException("Lượt đặt đã được huỷ trước đó");
        }
        if (!booking.getStartTime().isAfter(LocalDateTime.now(clock))) {
            throw new BadRequestException("Không thể huỷ lượt đặt đã bắt đầu");
        }
        booking.setStatus(BookingStatus.CANCELLED);
        return BookingResponse.from(booking);
    }

    private void validateTime(Field field, LocalDateTime start, LocalDateTime end) {
        if (!start.isAfter(LocalDateTime.now(clock))) {
            throw new BadRequestException("Giờ bắt đầu phải ở tương lai");
        }
        if (start.getMinute() != 0 || start.getSecond() != 0 || start.getNano() != 0) {
            throw new BadRequestException("Chỉ đặt theo giờ chẵn, ví dụ 18:00");
        }
        if (!start.toLocalDate().equals(end.minusNanos(1).toLocalDate())) {
            throw new BadRequestException("Lượt đặt không được kéo qua ngày hôm sau");
        }
        int endHour = end.getHour() == 0 ? 24 : end.getHour();
        if (start.getHour() < field.getOpenHour() || endHour > field.getCloseHour()) {
            throw new BadRequestException("Sân chỉ mở từ %d:00 đến %d:00"
                    .formatted(field.getOpenHour(), field.getCloseHour()));
        }
    }
}
