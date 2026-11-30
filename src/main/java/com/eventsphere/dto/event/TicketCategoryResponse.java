package com.eventsphere.dto.event;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record TicketCategoryResponse(UUID id, UUID eventId, String name, String description, BigDecimal price,
                                     String currency, int totalQuantity, int remainingQuantity, int maxPerCustomer,
                                     Instant salesStartsAt, Instant salesEndsAt, boolean active, boolean onSale) {
}
