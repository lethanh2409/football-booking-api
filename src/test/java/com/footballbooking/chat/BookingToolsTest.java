package com.footballbooking.chat;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.footballbooking.auth.AuthUser;
import com.footballbooking.booking.BookingService;
import com.footballbooking.chat.BookingTools.AvailableField;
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
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class BookingToolsTest {

    private static final ZoneId ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
    private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 14, 10, 0);

    @Mock
    private FieldService fieldService;
    @Mock
    private BookingService bookingService;

    private BookingTools tools;
    private Field field;

    @BeforeEach
    void setUp() {
        User u = new User();
        u.setId(2L);
        u.setRole(Role.PLAYER);
        Clock clock = Clock.fixed(NOW.atZone(ZONE).toInstant(), ZONE);
        tools = new BookingTools(fieldService, bookingService, new AuthUser(u), clock);

        field = new Field();
        field.setId(10L);
        field.setName("Sân test");
        field.setAddress("1 Test");
        field.setDistrict("Cầu Giấy");
        field.setFieldType(FieldType.FIVE_A_SIDE);
        field.setPricePerHour(BigDecimal.valueOf(300_000));
    }

    @Test
    void toolSchemas_areGeneratedForAllFourTools() {
        var callbacks = org.springframework.ai.support.ToolCallbacks.from(tools);

        assertThat(callbacks).extracting(c -> c.getToolDefinition().name())
                .containsExactlyInAnyOrder("searchAvailableFields", "getFreeHours", "proposeBooking", "myBookings");
        assertThat(callbacks).allSatisfy(c -> assertThat(c.getToolDefinition().inputSchema()).contains("\"type\""));
    }

    @Test
    void search_returnsFieldsWithTotalPrice() {
        LocalDateTime start = LocalDateTime.of(2026, 12, 15, 19, 0);
        when(fieldService.findAvailable("Cầu Giấy", null, start, 2)).thenReturn(List.of(field));

        Object result = tools.searchAvailableFields("2026-12-15", 19, 2, "Cầu Giấy", null);

        assertThat(result).asInstanceOf(org.assertj.core.api.InstanceOfAssertFactories.LIST)
                .singleElement()
                .satisfies(f -> assertThat(((AvailableField) f).totalPrice()).isEqualByComparingTo("600000"));
    }

    @Test
    void search_inThePast_returnsMessageInsteadOfQuerying() {
        Object result = tools.searchAvailableFields("2026-12-14", 8, 1, null, null);

        assertThat(result).isEqualTo("Thời điểm này đã qua");
        verify(fieldService, never()).findAvailable(any(), any(), any(), eq(1));
    }

    @Test
    void search_badDate_returnsMessage() {
        assertThat(tools.searchAvailableFields("15/12/2026", 19, 1, null, null))
                .isEqualTo("Ngày không hợp lệ, cần định dạng yyyy-MM-dd");
    }

    @Test
    void propose_freeSlot_addsProposalButDoesNotBook() {
        LocalDateTime start = LocalDateTime.of(2026, 12, 15, 19, 0);
        when(fieldService.getEntity(10L)).thenReturn(field);
        when(fieldService.findAvailable(isNull(), eq(FieldType.FIVE_A_SIDE), eq(start), eq(2))).thenReturn(List.of(field));

        tools.proposeBooking(10L, "2026-12-15", 19, 2);

        assertThat(tools.proposals()).singleElement().satisfies(p -> {
            assertThat(p.startTime()).isEqualTo(start);
            assertThat(p.totalPrice()).isEqualByComparingTo("600000");
        });
        verify(bookingService, never()).create(any(), any());
    }

    @Test
    void propose_takenSlot_noProposal() {
        when(fieldService.getEntity(10L)).thenReturn(field);
        when(fieldService.findAvailable(isNull(), any(), any(), eq(1))).thenReturn(List.of());

        String result = tools.proposeBooking(10L, "2026-12-15", 19, 1);

        assertThat(result).contains("không còn trống");
        assertThat(tools.proposals()).isEmpty();
    }

    @Test
    void propose_tooManyHours_rejected() {
        assertThat(tools.proposeBooking(10L, "2026-12-15", 19, 5)).isEqualTo("Chỉ đặt được từ 1 đến 3 giờ");
        assertThat(tools.proposals()).isEmpty();
    }
}
