package com.eventsphere.dto.organizer;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record OrganizerDecisionRequest(@NotNull Boolean approve, @Size(max = 500) String note) {
}
