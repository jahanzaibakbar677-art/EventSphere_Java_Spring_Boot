package com.eventsphere.dto.event;

import com.eventsphere.entity.enums.EventStatus;
import com.eventsphere.entity.enums.PublicationStatus;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record EventSummaryResponse(UUID id, String title, String categoryCode, String categoryName, UUID organizerId,
                                   String organizerName, UUID venueId, String venueName, String city, String country,
                                   Instant startsAt, Instant endsAt, BigDecimal fromPrice, String currency,
                                   EventStatus status, PublicationStatus publicationStatus) {
}
