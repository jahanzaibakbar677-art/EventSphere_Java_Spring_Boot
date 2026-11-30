package com.eventsphere.controller;

import com.eventsphere.dto.common.PageRequests;
import com.eventsphere.dto.common.PageResponse;
import com.eventsphere.dto.ticket.AttendeeTicketResponse;
import com.eventsphere.dto.ticket.TicketResponse;
import com.eventsphere.dto.ticket.TicketVerificationResponse;
import com.eventsphere.dto.ticket.VerifyTicketRequest;
import com.eventsphere.entity.enums.TicketStatus;
import com.eventsphere.security.AppUserPrincipal;
import com.eventsphere.service.TicketService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.data.domain.Sort;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@Tag(name = "Tickets")
public class TicketController {

    private final TicketService ticketService;

    public TicketController(TicketService ticketService) {
        this.ticketService = ticketService;
    }

    @GetMapping("/api/v1/tickets")
    @Operation(summary = "My tickets")
    public PageResponse<TicketResponse> mine(@RequestParam(defaultValue = "0") int page,
                                             @RequestParam(defaultValue = "20") int size,
                                             @AuthenticationPrincipal AppUserPrincipal actor) {
        return ticketService.listMine(actor, PageRequests.of(page, size, Sort.by(Sort.Direction.DESC, "issuedAt")));
    }

    @GetMapping("/api/v1/tickets/{ticketId}")
    public TicketResponse get(@PathVariable UUID ticketId, @AuthenticationPrincipal AppUserPrincipal actor) {
        return ticketService.getMine(ticketId, actor);
    }

    @GetMapping(value = "/api/v1/tickets/{ticketId}/qr", produces = MediaType.IMAGE_PNG_VALUE)
    @Operation(summary = "QR code (PNG) encoding the ticket verification token")
    public ResponseEntity<byte[]> qr(@PathVariable UUID ticketId, @AuthenticationPrincipal AppUserPrincipal actor) {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .contentType(MediaType.IMAGE_PNG)
                .body(ticketService.qrCode(ticketId, actor));
    }

    @PostMapping("/api/v1/tickets/verify")
    @PreAuthorize("hasAnyRole('ORGANIZER', 'ADMIN')")
    @Operation(summary = "Verify a scanned ticket token (no state change)")
    public TicketVerificationResponse verify(@Valid @RequestBody VerifyTicketRequest request,
                                             @AuthenticationPrincipal AppUserPrincipal actor) {
        return ticketService.verify(request.token(), actor);
    }

    @PostMapping("/api/v1/tickets/{ticketId}/check-in")
    @PreAuthorize("hasAnyRole('ORGANIZER', 'ADMIN')")
    @Operation(summary = "Check a valid ticket in (marks it USED; a second check-in returns 409)")
    public TicketVerificationResponse checkIn(@PathVariable UUID ticketId, @AuthenticationPrincipal AppUserPrincipal actor) {
        return ticketService.checkIn(ticketId, actor);
    }

    @GetMapping("/api/v1/events/{eventId}/attendees")
    @PreAuthorize("hasAnyRole('ORGANIZER', 'ADMIN')")
    @Operation(summary = "Attendee tickets for an event you manage")
    public PageResponse<AttendeeTicketResponse> attendees(@PathVariable UUID eventId,
                                                          @RequestParam(required = false) TicketStatus status,
                                                          @RequestParam(defaultValue = "0") int page,
                                                          @RequestParam(defaultValue = "50") int size,
                                                          @AuthenticationPrincipal AppUserPrincipal actor) {
        return ticketService.attendees(eventId, status, actor, PageRequests.of(page, size, Sort.by("issuedAt")));
    }
}
