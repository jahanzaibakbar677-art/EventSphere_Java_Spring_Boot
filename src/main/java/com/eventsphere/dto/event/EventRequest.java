package com.eventsphere.dto.event;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.util.UUID;

/** Create/update payload. Cross-field date rules are enforced by EventScheduleValidator. */
public record EventRequest(
        @NotBlank @Size(max = 200) String title,
        @Size(max = 5000) String description,
        @NotNull UUID categoryId,
        @NotNull UUID venueId,
        @NotNull Instant startsAt,
        @NotNull Instant endsAt,
        @NotNull Instant bookingOpensAt,
        @NotNull Instant bookingClosesAt,
        @NotNull @Min(1) @Max(1_000_000) Integer capacity,
        @Pattern(regexp = "^[A-Z]{3}$", message = "must be an ISO-4217 code such as USD") String currency) {
}
