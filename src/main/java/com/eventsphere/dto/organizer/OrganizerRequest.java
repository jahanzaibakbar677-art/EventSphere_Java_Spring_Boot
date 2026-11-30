package com.eventsphere.dto.organizer;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** Used both to apply as an organizer and to update the business profile. */
public record OrganizerRequest(
        @NotBlank @Size(max = 150) String businessName,
        @NotBlank @Email @Size(max = 255) String businessEmail,
        @Pattern(regexp = "^[+0-9 ()-]{6,30}$", message = "must be a valid phone number") String businessPhone,
        @Size(max = 255) @Pattern(regexp = "^https?://.+", message = "must be an http(s) URL") String website,
        @Size(max = 2000) String description) {
}
