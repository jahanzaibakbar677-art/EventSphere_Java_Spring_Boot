package com.eventsphere.dto.ticket;

import com.eventsphere.entity.enums.TicketStatus;

import java.time.Instant;
import java.util.UUID;

/** A customer's own ticket, including its verification token and QR-code link. */
public record TicketResponse(UUID id, String ticketCode, UUID bookingId, String bookingReference, UUID eventId,
                             String eventTitle, String venueName, Instant eventStartsAt, String ticketCategory,
                             TicketStatus status, Instant issuedAt, Instant checkedInAt, String verificationToken,
                             String qrCodeUrl) {
}
