package com.eventsphere.mapper;

import com.eventsphere.dto.event.EventCategoryResponse;
import com.eventsphere.dto.event.EventDetailsResponse;
import com.eventsphere.dto.event.EventSummaryResponse;
import com.eventsphere.dto.event.TicketCategoryResponse;
import com.eventsphere.entity.Event;
import com.eventsphere.entity.EventCategory;
import com.eventsphere.entity.TicketCategory;
import com.eventsphere.entity.Venue;

import java.time.Instant;

public final class EventMapper {

    private EventMapper() {
    }

    public static EventCategoryResponse toCategory(EventCategory c) {
        return new EventCategoryResponse(c.getId(), c.getCode(), c.getName(), c.getDescription());
    }

    public static EventSummaryResponse toSummary(Event e) {
        Venue v = e.getVenue();
        return new EventSummaryResponse(e.getId(), e.getTitle(), e.getCategory().getCode(), e.getCategory().getName(),
                e.getOrganizer().getId(), e.getOrganizer().getBusinessName(), v.getId(), v.getName(), v.getCity(),
                v.getCountry(), e.getStartsAt(), e.getEndsAt(), e.getMinPrice(), e.getCurrency(), e.getStatus(),
                e.getPublicationStatus());
    }

    public static EventDetailsResponse toDetails(Event e) {
        Venue v = e.getVenue();
        return new EventDetailsResponse(e.getId(), e.getTitle(), e.getDescription(), toCategory(e.getCategory()),
                new EventDetailsResponse.OrganizerSummary(e.getOrganizer().getId(), e.getOrganizer().getBusinessName()),
                new EventDetailsResponse.VenueSummary(v.getId(), v.getName(), v.getAddressLine(), v.getCity(),
                        v.getCountry(), v.getCapacity()),
                e.getStartsAt(), e.getEndsAt(), e.getBookingOpensAt(), e.getBookingClosesAt(), e.getCapacity(),
                e.getMinPrice(), e.getCurrency(), e.getStatus(), e.getPublicationStatus(), e.getPublishedAt(),
                e.getCancelledAt(), e.getCancellationReason(), e.getCreatedAt(), e.getUpdatedAt());
    }

    public static TicketCategoryResponse toTicketCategory(TicketCategory tc, String currency, Instant now) {
        return new TicketCategoryResponse(tc.getId(), tc.getEvent().getId(), tc.getName(), tc.getDescription(),
                tc.getPrice(), currency, tc.getTotalQuantity(), tc.getRemainingQuantity(), tc.getMaxPerCustomer(),
                tc.getSalesStartsAt(), tc.getSalesEndsAt(), tc.isActive(),
                tc.isOnSale(now) && tc.getRemainingQuantity() > 0);
    }
}
