package com.eventsphere.dto.event;

import java.util.UUID;

public record EventCategoryResponse(UUID id, String code, String name, String description) {
}
