package com.eventsphere.dto.venue;

import java.time.Instant;
import java.util.UUID;

public record VenueResponse(UUID id, String name, String addressLine, String city, String country, int capacity,
                            String description, String facilities, boolean active, Instant createdAt) {
}
