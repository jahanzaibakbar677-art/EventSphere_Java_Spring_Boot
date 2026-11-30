package com.eventsphere.controller;

import com.eventsphere.dto.booking.BookingResponse;
import com.eventsphere.dto.booking.CancelBookingRequest;
import com.eventsphere.dto.booking.CreateBookingRequest;
import com.eventsphere.dto.common.PageRequests;
import com.eventsphere.dto.common.PageResponse;
import com.eventsphere.entity.enums.BookingStatus;
import com.eventsphere.security.AppUserPrincipal;
import com.eventsphere.service.BookingService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/bookings")
@Tag(name = "Bookings")
public class BookingController {

    private final BookingService bookingService;

    public BookingController(BookingService bookingService) {
        this.bookingService = bookingService;
    }

    @PostMapping
    @PreAuthorize("hasRole('CUSTOMER')")
    @Operation(summary = "Reserve tickets (creates a PENDING booking that expires if unpaid)")
    public ResponseEntity<BookingResponse> create(@Valid @RequestBody CreateBookingRequest request,
                                                  @AuthenticationPrincipal AppUserPrincipal actor) {
        return ResponseEntity.status(HttpStatus.CREATED).body(bookingService.create(actor, request));
    }

    @GetMapping
    @Operation(summary = "Booking history; with eventId, organizers/admins see that event's bookings")
    public PageResponse<BookingResponse> list(@RequestParam(required = false) UUID eventId,
                                              @RequestParam(required = false) BookingStatus status,
                                              @RequestParam(defaultValue = "0") int page,
                                              @RequestParam(defaultValue = "20") int size,
                                              @AuthenticationPrincipal AppUserPrincipal actor) {
        return bookingService.list(actor, eventId, status,
                PageRequests.of(page, size, Sort.by(Sort.Direction.DESC, "createdAt")));
    }

    @GetMapping("/{bookingId}")
    public BookingResponse get(@PathVariable UUID bookingId, @AuthenticationPrincipal AppUserPrincipal actor) {
        return bookingService.get(bookingId, actor);
    }

    @PostMapping("/{bookingId}/cancel")
    @Operation(summary = "Cancel an unpaid reservation and release its tickets")
    public BookingResponse cancel(@PathVariable UUID bookingId,
                                  @Valid @RequestBody(required = false) CancelBookingRequest request,
                                  @AuthenticationPrincipal AppUserPrincipal actor) {
        return bookingService.cancel(bookingId, actor, request != null ? request.reason() : null);
    }
}
