package com.eventsphere.mapper;

import com.eventsphere.dto.venue.VenueResponse;
import com.eventsphere.entity.Venue;

public final class VenueMapper {

    private VenueMapper() {
    }

    public static VenueResponse toResponse(Venue v) {
        return new VenueResponse(v.getId(), v.getName(), v.getAddressLine(), v.getCity(), v.getCountry(),
                v.getCapacity(), v.getDescription(), v.getFacilities(), v.isActive(), v.getCreatedAt());
    }
}
