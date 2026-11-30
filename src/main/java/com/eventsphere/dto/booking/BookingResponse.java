package com.eventsphere.dto.booking;

import com.eventsphere.entity.enums.BookingStatus;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record BookingResponse(UUID id, String reference, UUID eventId, String eventTitle, Instant eventStartsAt,
                              UUID customerId, BookingStatus status, BigDecimal totalAmount, String currency,
                              Instant expiresAt, Instant confirmedAt, Instant cancelledAt, String cancellationReason,
                              List<Item> items, Instant createdAt) {

    public record Item(UUID id, UUID ticketCategoryId, String ticketCategoryName, int quantity, BigDecimal unitPrice,
                       BigDecimal lineTotal) {
    }
}
