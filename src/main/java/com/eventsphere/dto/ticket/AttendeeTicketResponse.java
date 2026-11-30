package com.eventsphere.dto.ticket;

import com.eventsphere.entity.enums.TicketStatus;

import java.time.Instant;
import java.util.UUID;

/** Organizer view of a ticket: attendee name only, no contact details and no verification token. */
public record AttendeeTicketResponse(UUID id, String ticketCode, String ticketCategory, String attendeeName,
                                     String bookingReference, TicketStatus status, Instant issuedAt,
                                     Instant checkedInAt) {
}
