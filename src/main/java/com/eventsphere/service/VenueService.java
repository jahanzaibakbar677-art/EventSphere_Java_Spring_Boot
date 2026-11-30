package com.eventsphere.service;

import com.eventsphere.dto.common.PageResponse;
import com.eventsphere.dto.venue.VenueRequest;
import com.eventsphere.dto.venue.VenueResponse;
import com.eventsphere.entity.Venue;
import com.eventsphere.exception.BusinessRuleException;
import com.eventsphere.exception.NotFoundException;
import com.eventsphere.mapper.VenueMapper;
import com.eventsphere.repository.EventRepository;
import com.eventsphere.repository.VenueRepository;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Locale;
import java.util.UUID;

@Service
public class VenueService {

    private final VenueRepository venueRepository;
    private final EventRepository eventRepository;
    private final EventCacheService eventCacheService;
    private final AuditService auditService;

    public VenueService(VenueRepository venueRepository, EventRepository eventRepository,
                        EventCacheService eventCacheService, AuditService auditService) {
        this.venueRepository = venueRepository;
        this.eventRepository = eventRepository;
        this.eventCacheService = eventCacheService;
        this.auditService = auditService;
    }

    @Transactional
    public VenueResponse create(VenueRequest request) {
        Venue venue = new Venue(request.name().trim(), request.addressLine().trim(), request.city().trim(),
                request.country().trim(), request.capacity());
        venue.setDescription(request.description());
        venue.setFacilities(request.facilities());
        venueRepository.save(venue);
        auditService.record(AuditActions.VENUE_CREATED, "Venue", venue.getId(), "name", venue.getName());
        return VenueMapper.toResponse(venue);
    }

    @Transactional
    public VenueResponse update(UUID venueId, VenueRequest request) {
        Venue venue = load(venueId);
        int largestEvent = eventRepository.maxScheduledCapacityAtVenue(venueId);
        if (request.capacity() < largestEvent) {
            throw new BusinessRuleException("VENUE_CAPACITY_TOO_SMALL",
                    "Capacity cannot be lower than a scheduled event at this venue (" + largestEvent + ").");
        }
        venue.setName(request.name().trim());
        venue.setAddressLine(request.addressLine().trim());
        venue.setCity(request.city().trim());
        venue.setCountry(request.country().trim());
        venue.setCapacity(request.capacity());
        venue.setDescription(request.description());
        venue.setFacilities(request.facilities());
        auditService.record(AuditActions.VENUE_UPDATED, "Venue", venueId);
        eventCacheService.evictAllAfterCommit(); // venue data is embedded in cached event details
        return VenueMapper.toResponse(venue);
    }

    /** Soft delete: existing events keep the venue, new events cannot use it. */
    @Transactional
    public VenueResponse deactivate(UUID venueId) {
        Venue venue = load(venueId);
        venue.setActive(false);
        auditService.record(AuditActions.VENUE_DEACTIVATED, "Venue", venueId);
        return VenueMapper.toResponse(venue);
    }

    @Transactional(readOnly = true)
    public VenueResponse get(UUID venueId) {
        return VenueMapper.toResponse(load(venueId));
    }

    @Transactional(readOnly = true)
    public PageResponse<VenueResponse> list(String city, boolean includeInactive, Pageable pageable) {
        Specification<Venue> spec = (root, query, cb) -> cb.conjunction();
        if (!includeInactive) {
            spec = spec.and((r, q, cb) -> cb.isTrue(r.get("active")));
        }
        if (city != null && !city.isBlank()) {
            String value = city.trim().toLowerCase(Locale.ROOT);
            spec = spec.and((r, q, cb) -> cb.equal(cb.lower(r.get("city")), value));
        }
        return PageResponse.of(venueRepository.findAll(spec, pageable), VenueMapper::toResponse);
    }

    Venue load(UUID venueId) {
        return venueRepository.findById(venueId).orElseThrow(() -> new NotFoundException("Venue", venueId));
    }
}
