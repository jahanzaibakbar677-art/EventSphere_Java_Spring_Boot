package com.eventsphere.dto.event;

import com.eventsphere.entity.enums.EventStatus;
import com.eventsphere.entity.enums.PublicationStatus;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/**
 * Discovery filters. {@code publicationStatus} and {@code status} are honoured only on management
 * endpoints; public discovery always forces PUBLISHED + SCHEDULED.
 */
public record EventSearchCriteria(
        String q,
        String category,
        String city,
        Instant from,
        Instant to,
        BigDecimal minPrice,
        BigDecimal maxPrice,
        UUID organizerId,
        PublicationStatus publicationStatus,
        EventStatus status) {
}
