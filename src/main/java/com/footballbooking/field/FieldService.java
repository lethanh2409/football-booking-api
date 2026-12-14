package com.footballbooking.field;

import com.footballbooking.auth.AuthUser;
import com.footballbooking.booking.Booking;
import com.footballbooking.booking.BookingRepository;
import com.footballbooking.common.BadRequestException;
import com.footballbooking.common.ForbiddenException;
import com.footballbooking.common.NotFoundException;
import com.footballbooking.field.FieldDtos.FieldRequest;
import com.footballbooking.field.FieldDtos.FieldResponse;
import com.footballbooking.field.FieldDtos.TimeSlot;
import com.footballbooking.review.ReviewRepository;
import com.footballbooking.review.ReviewRepository.RatingStats;
import com.footballbooking.user.Role;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class FieldService {

    private final FieldRepository fieldRepository;
    private final BookingRepository bookingRepository;
    private final ReviewRepository reviewRepository;
    private final Clock clock;

    public Page<FieldResponse> search(String district, FieldType type, Pageable pageable) {
        return fieldRepository.search(blankToNull(district), type, pageable).map(this::toResponse);
    }

    public FieldResponse get(Long id) {
        return toResponse(getEntity(id));
    }

    public Field getEntity(Long id) {
        return fieldRepository.findById(id)
                .filter(Field::isActive)
                .orElseThrow(() -> new NotFoundException("Không tìm thấy sân #" + id));
    }

    /** Active and inactive fields owned by the current user, for the owner dashboard. */
    public List<FieldResponse> mine(AuthUser owner) {
        return fieldRepository.findByOwnerId(owner.id()).stream().map(this::toResponse).toList();
    }

    @Transactional
    public FieldResponse create(FieldRequest request, AuthUser owner) {
        Field field = new Field();
        field.setOwner(owner.user());
        apply(field, request);
        return toResponse(fieldRepository.save(field));
    }

    @Transactional
    public FieldResponse update(Long id, FieldRequest request, AuthUser currentUser) {
        Field field = getEntity(id);
        checkOwner(field, currentUser);
        apply(field, request);
        return toResponse(field);
    }

    /**
     * Splits the field's opening hours on a given day into 1-hour slots and marks
     * each slot as free or taken by an active booking.
     */
    public List<TimeSlot> availability(Long fieldId, LocalDate date) {
        Field field = getEntity(fieldId);
        LocalDateTime dayStart = date.atStartOfDay();
        List<Booking> bookings = bookingRepository.findActiveInRange(
                fieldId, dayStart.plusHours(field.getOpenHour()), dayStart.plusHours(field.getCloseHour()));

        LocalDateTime now = LocalDateTime.now(clock);
        List<TimeSlot> slots = new ArrayList<>();
        for (int hour = field.getOpenHour(); hour < field.getCloseHour(); hour++) {
            LocalDateTime start = dayStart.plusHours(hour);
            LocalDateTime end = start.plusHours(1);
            boolean taken = bookings.stream()
                    .anyMatch(b -> b.getStartTime().isBefore(end) && b.getEndTime().isAfter(start));
            slots.add(new TimeSlot(start, end, !taken && start.isAfter(now)));
        }
        return slots;
    }

    /**
     * Active fields that are open and have no booking in [start, start + hours).
     * Used by the chatbot to answer "which fields are free on Saturday at 19:00?".
     */
    public List<Field> findAvailable(String district, FieldType type, LocalDateTime start, int hours) {
        LocalDateTime end = start.plusHours(hours);
        int endHour = end.getHour() == 0 ? 24 : end.getHour();
        return fieldRepository.search(blankToNull(district), type, PageRequest.of(0, 50)).stream()
                .filter(f -> start.getHour() >= f.getOpenHour() && endHour <= f.getCloseHour())
                .filter(f -> bookingRepository.findActiveInRange(f.getId(), start, end).isEmpty())
                .toList();
    }

    public List<String> districts() {
        return fieldRepository.findActiveDistricts();
    }

    public void checkOwner(Field field, AuthUser user) {
        boolean isAdmin = user.user().getRole() == Role.ADMIN;
        if (!isAdmin && !field.getOwner().getId().equals(user.id())) {
            throw new ForbiddenException("Bạn không phải chủ sân này");
        }
    }

    private void apply(Field field, FieldRequest request) {
        if (request.closeHour() <= request.openHour()) {
            throw new BadRequestException("Giờ đóng cửa phải sau giờ mở cửa");
        }
        field.setName(request.name().trim());
        field.setAddress(request.address().trim());
        field.setDistrict(request.district().trim());
        field.setFieldType(request.fieldType());
        field.setPricePerHour(request.pricePerHour());
        field.setOpenHour((short) request.openHour());
        field.setCloseHour((short) request.closeHour());
        field.setDescription(request.description());
    }

    private FieldResponse toResponse(Field f) {
        RatingStats stats = reviewRepository.statsForField(f.getId());
        return new FieldResponse(f.getId(), f.getName(), f.getAddress(), f.getDistrict(), f.getFieldType(),
                f.getPricePerHour(), f.getOpenHour(), f.getCloseHour(), f.getDescription(),
                f.getOwner().getId(), f.getOwner().getFullName(),
                stats.getAverage(), stats.getCount());
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }
}
