package com.footballbooking.booking;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDateTime;

public final class BookingDtos {

    private BookingDtos() {
    }

    public record CreateBookingRequest(
            @NotNull Long fieldId,
            @NotNull LocalDateTime startTime,
            @Min(1) @Max(3) int hours,
            @Size(max = 500) String note) {
    }

    public record BookingResponse(
            Long id, Long fieldId, String fieldName, String fieldAddress,
            Long userId, String userName, String userPhone,
            LocalDateTime startTime, LocalDateTime endTime,
            BigDecimal totalPrice, BookingStatus status, String note, LocalDateTime createdAt) {

        public static BookingResponse from(Booking b) {
            var f = b.getField();
            var u = b.getUser();
            return new BookingResponse(b.getId(), f.getId(), f.getName(), f.getAddress(),
                    u.getId(), u.getFullName(), u.getPhone(),
                    b.getStartTime(), b.getEndTime(), b.getTotalPrice(), b.getStatus(), b.getNote(),
                    b.getCreatedAt());
        }
    }
}
