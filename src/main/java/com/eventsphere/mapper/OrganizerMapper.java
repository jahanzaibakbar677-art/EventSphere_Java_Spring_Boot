package com.eventsphere.mapper;

import com.eventsphere.dto.organizer.OrganizerResponse;
import com.eventsphere.entity.Organizer;

public final class OrganizerMapper {

    private OrganizerMapper() {
    }

    public static OrganizerResponse toResponse(Organizer o) {
        return new OrganizerResponse(o.getId(), o.getUser().getId(), o.getUser().getFullName(), o.getBusinessName(),
                o.getBusinessEmail(), o.getBusinessPhone(), o.getWebsite(), o.getDescription(),
                o.getVerificationStatus(), o.isActive(), o.getVerifiedAt(), o.getCreatedAt());
    }
}
