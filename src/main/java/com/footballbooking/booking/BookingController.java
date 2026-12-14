package com.footballbooking.booking;

import com.footballbooking.auth.AuthUser;
import com.footballbooking.booking.BookingDtos.BookingResponse;
import com.footballbooking.booking.BookingDtos.CreateBookingRequest;
import jakarta.validation.Valid;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/bookings")
@RequiredArgsConstructor
public class BookingController {

    private final BookingService bookingService;

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public BookingResponse create(@Valid @RequestBody CreateBookingRequest request,
                                  @AuthenticationPrincipal AuthUser user) {
        return bookingService.create(request, user);
    }

    @GetMapping("/me")
    public List<BookingResponse> myBookings(@AuthenticationPrincipal AuthUser user) {
        return bookingService.myBookings(user);
    }

    @GetMapping("/owner")
    @PreAuthorize("hasAnyRole('OWNER','ADMIN')")
    public List<BookingResponse> ownerBookings(@AuthenticationPrincipal AuthUser user) {
        return bookingService.ownerBookings(user);
    }

    @PatchMapping("/{id}/cancel")
    public BookingResponse cancel(@PathVariable Long id, @AuthenticationPrincipal AuthUser user) {
        return bookingService.cancel(id, user);
    }
}
