package com.eventsphere.dto.ticket;

import com.eventsphere.entity.enums.TicketStatus;

import java.time.Instant;
import java.util.UUID;

/** Safe verification result: no personal data beyond what door staff need. */
public record TicketVerificationResponse(Result result, boolean admissible, UUID ticketId, String ticketCode,
                                         UUID eventId, String eventTitle, String ticketCategory, TicketStatus status,
                                         Instant checkedInAt, String message) {

    public enum Result { VALID, ALREADY_USED, CANCELLED, REFUNDED, EVENT_CANCELLED, INVALID }

    public static TicketVerificationResponse invalid() {
        return new TicketVerificationResponse(Result.INVALID, false, null, null, null, null, null, null, null,
                "Ticket not recognised");
    }
}
