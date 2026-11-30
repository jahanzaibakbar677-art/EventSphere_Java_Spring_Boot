package com.eventsphere.dto.event;

import com.eventsphere.entity.enums.EventStatus;
import com.eventsphere.entity.enums.PublicationStatus;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/** Static event information. Safe to cache: contains no live ticket inventory. */
public record EventDetailsResponse(UUID id, String title, String description, EventCategoryResponse category,
                                   OrganizerSummary organizer, VenueSummary venue, Instant startsAt, Instant endsAt,
                                   Instant bookingOpensAt, Instant bookingClosesAt, int capacity,
                                   BigDecimal fromPrice, String currency, EventStatus status,
                                   PublicationStatus publicationStatus, Instant publishedAt, Instant cancelledAt,
                                   String cancellationReason, Instant createdAt, Instant updatedAt) {

    public record OrganizerSummary(UUID id, String businessName) {
    }

    public record VenueSummary(UUID id, String name, String addressLine, String city, String country, int capacity) {
    }
}
