package com.eventsphere.dto.event;

import java.util.List;

/** Cached static details combined with live (never cached) ticket availability. */
public record EventWithTicketsResponse(EventDetailsResponse event, List<TicketCategoryResponse> ticketCategories,
                                       boolean bookingOpen) {
}
