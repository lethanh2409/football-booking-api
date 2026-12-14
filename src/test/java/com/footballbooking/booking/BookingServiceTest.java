package com.footballbooking.booking;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.footballbooking.auth.AuthUser;
import com.footballbooking.booking.BookingDtos.BookingResponse;
import com.footballbooking.booking.BookingDtos.CreateBookingRequest;
import com.footballbooking.common.BadRequestException;
import com.footballbooking.common.ConflictException;
import com.footballbooking.common.ForbiddenException;
import com.footballbooking.field.Field;
import com.footballbooking.field.FieldService;
import com.footballbooking.field.FieldType;
import com.footballbooking.user.Role;
import com.footballbooking.user.User;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;

@ExtendWith(MockitoExtension.class)
class BookingServiceTest {

    private static final ZoneId ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
    /** "Now" in every test: 14/12/2026 10:00. */
    private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 14, 10, 0);
    private static final LocalDateTime TOMORROW_18H = LocalDateTime.of(2026, 12, 15, 18, 0);

    @Mock
    private BookingRepository bookingRepository;
    @Mock
    private FieldService fieldService;

    private BookingService service;
    private Field field;
    private AuthUser player;
    private AuthUser owner;

    @BeforeEach
    void setUp() {
        Clock clock = Clock.fixed(NOW.atZone(ZONE).toInstant(), ZONE);
        service = new BookingService(bookingRepository, fieldService, clock);

        owner = new AuthUser(user(1L, Role.OWNER));
        player = new AuthUser(user(2L, Role.PLAYER));

        field = new Field();
        field.setId(10L);
        field.setOwner(owner.user());
        field.setName("Sân test");
        field.setAddress("1 Test");
        field.setDistrict("Cầu Giấy");
        field.setFieldType(FieldType.FIVE_A_SIDE);
        field.setPricePerHour(BigDecimal.valueOf(300_000));
        field.setOpenHour((short) 6);
        field.setCloseHour((short) 23);
    }

    @Test
    void create_freeSlot_savesBookingWithCorrectPrice() {
        when(fieldService.getEntity(10L)).thenReturn(field);
        when(bookingRepository.findActiveInRange(eq(10L), any(), any())).thenReturn(List.of());

        BookingResponse result = service.create(new CreateBookingRequest(10L, TOMORROW_18H, 2, null), player);

        assertThat(result.endTime()).isEqualTo(TOMORROW_18H.plusHours(2));
        assertThat(result.totalPrice()).isEqualByComparingTo("600000");
        assertThat(result.status()).isEqualTo(BookingStatus.CONFIRMED);
        verify(bookingRepository).saveAndFlush(any(Booking.class));
    }

    @Test
    void create_overlappingSlot_throwsConflict() {
        when(fieldService.getEntity(10L)).thenReturn(field);
        when(bookingRepository.findActiveInRange(eq(10L), any(), any())).thenReturn(List.of(new Booking()));

        assertThatThrownBy(() -> service.create(new CreateBookingRequest(10L, TOMORROW_18H, 1, null), player))
                .isInstanceOf(ConflictException.class);
        verify(bookingRepository, never()).saveAndFlush(any());
    }

    @Test
    void create_raceLostAtDatabase_throwsConflict() {
        // Both requests passed the check, but the DB constraint rejects the second insert.
        when(fieldService.getEntity(10L)).thenReturn(field);
        when(bookingRepository.findActiveInRange(eq(10L), any(), any())).thenReturn(List.of());
        when(bookingRepository.saveAndFlush(any())).thenThrow(new DataIntegrityViolationException("overlap"));

        assertThatThrownBy(() -> service.create(new CreateBookingRequest(10L, TOMORROW_18H, 1, null), player))
                .isInstanceOf(ConflictException.class);
    }

    @Test
    void create_inThePast_throwsBadRequest() {
        when(fieldService.getEntity(10L)).thenReturn(field);

        assertThatThrownBy(() -> service.create(new CreateBookingRequest(10L, NOW.minusHours(1), 1, null), player))
                .isInstanceOf(BadRequestException.class);
    }

    @Test
    void create_notOnTheHour_throwsBadRequest() {
        when(fieldService.getEntity(10L)).thenReturn(field);

        assertThatThrownBy(() -> service.create(
                new CreateBookingRequest(10L, TOMORROW_18H.plusMinutes(30), 1, null), player))
                .isInstanceOf(BadRequestException.class);
    }

    @Test
    void create_outsideOpeningHours_throwsBadRequest() {
        when(fieldService.getEntity(10L)).thenReturn(field);

        LocalDateTime tooLate = LocalDateTime.of(2026, 12, 15, 22, 0); // 22h + 2h = 24h > close 23h
        assertThatThrownBy(() -> service.create(new CreateBookingRequest(10L, tooLate, 2, null), player))
                .isInstanceOf(BadRequestException.class);
    }

    @Test
    void cancel_byStranger_throwsForbidden() {
        Booking booking = booking(player.user());
        when(bookingRepository.findById(5L)).thenReturn(Optional.of(booking));
        AuthUser stranger = new AuthUser(user(99L, Role.PLAYER));

        assertThatThrownBy(() -> service.cancel(5L, stranger)).isInstanceOf(ForbiddenException.class);
    }

    @Test
    void cancel_byFieldOwner_setsCancelled() {
        Booking booking = booking(player.user());
        when(bookingRepository.findById(5L)).thenReturn(Optional.of(booking));

        BookingResponse result = service.cancel(5L, owner);

        assertThat(result.status()).isEqualTo(BookingStatus.CANCELLED);
    }

    private Booking booking(User bookedBy) {
        Booking b = new Booking();
        b.setId(5L);
        b.setField(field);
        b.setUser(bookedBy);
        b.setStartTime(TOMORROW_18H);
        b.setEndTime(TOMORROW_18H.plusHours(1));
        b.setTotalPrice(BigDecimal.valueOf(300_000));
        b.setStatus(BookingStatus.CONFIRMED);
        return b;
    }

    private static User user(Long id, Role role) {
        User u = new User();
        u.setId(id);
        u.setEmail("u" + id + "@test.vn");
        u.setFullName("User " + id);
        u.setRole(role);
        return u;
    }
}
