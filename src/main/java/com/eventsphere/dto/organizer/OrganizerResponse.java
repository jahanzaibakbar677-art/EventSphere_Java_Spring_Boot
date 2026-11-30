package com.eventsphere.dto.organizer;

import com.eventsphere.entity.enums.VerificationStatus;

import java.time.Instant;
import java.util.UUID;

public record OrganizerResponse(UUID id, UUID userId, String contactName, String businessName, String businessEmail,
                                String businessPhone, String website, String description,
                                VerificationStatus verificationStatus, boolean active, Instant verifiedAt,
                                Instant createdAt) {
}
