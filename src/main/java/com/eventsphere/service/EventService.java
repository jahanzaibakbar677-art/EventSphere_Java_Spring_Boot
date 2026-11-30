package com.eventsphere.service;

import com.eventsphere.dto.common.PageResponse;
import com.eventsphere.dto.event.EventDetailsResponse;
import com.eventsphere.dto.event.EventRequest;
import com.eventsphere.dto.event.EventSearchCriteria;
import com.eventsphere.dto.event.EventSummaryResponse;
import com.eventsphere.entity.Event;
import com.eventsphere.entity.EventCategory;
import com.eventsphere.entity.Organizer;
import com.eventsphere.entity.Venue;
import com.eventsphere.entity.enums.EventStatus;
import com.eventsphere.entity.enums.PublicationStatus;
import com.eventsphere.exception.BusinessRuleException;
import com.eventsphere.exception.ConflictException;
import com.eventsphere.exception.NotFoundException;
import com.eventsphere.mapper.EventMapper;
import com.eventsphere.repository.EventCategoryRepository;
import com.eventsphere.repository.EventRepository;
import com.eventsphere.repository.TicketCategoryRepository;
import com.eventsphere.repository.VenueRepository;
import com.eventsphere.security.AppUserPrincipal;
import com.eventsphere.validation.EventScheduleValidator;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.UUID;

/** Event management for organizers (own events) and administrators (all events). */
@Service
public class EventService {

    private final EventRepository eventRepository;
    private final EventCategoryRepository categoryRepository;
    private final VenueRepository venueRepository;
    private final TicketCategoryRepository ticketCategoryRepository;
    private final EventAccessPolicy accessPolicy;
    private final EventScheduleValidator scheduleValidator;
    private final EventCacheService cacheService;
    private final AuditService auditService;
    private final Clock clock;

    public EventService(EventRepository eventRepository, EventCategoryRepository categoryRepository,
                        VenueRepository venueRepository, TicketCategoryRepository ticketCategoryRepository,
                        EventAccessPolicy accessPolicy, EventScheduleValidator scheduleValidator,
                        EventCacheService cacheService, AuditService auditService, Clock clock) {
        this.eventRepository = eventRepository;
        this.categoryRepository = categoryRepository;
        this.venueRepository = venueRepository;
        this.ticketCategoryRepository = ticketCategoryRepository;
        this.accessPolicy = accessPolicy;
        this.scheduleValidator = scheduleValidator;
        this.cacheService = cacheService;
        this.auditService = auditService;
        this.clock = clock;
    }

    @Transactional
    public EventDetailsResponse create(AppUserPrincipal actor, EventRequest request) {
        Organizer organizer = accessPolicy.requireActiveOrganizer(actor);
        Instant now = clock.instant();
        scheduleValidator.validateEventSchedule(request.startsAt(), request.endsAt(), request.bookingOpensAt(),
                request.bookingClosesAt(), now);
        EventCategory category = loadCategory(request.categoryId());
        Venue venue = loadActiveVenue(request.venueId());
        requireWithinVenue(request.capacity(), venue);

        Event event = new Event(organizer, category, venue, request.title().trim());
        applySchedule(event, request);
        event.setCurrency(request.currency() != null ? request.currency() : "USD");
        eventRepository.save(event);

        auditService.record(AuditActions.EVENT_CREATED, "Event", event.getId(), "title", event.getTitle(),
                "organizerId", organizer.getId());
        return EventMapper.toDetails(event);
    }

    @Transactional
    public EventDetailsResponse update(UUID eventId, AppUserPrincipal actor, EventRequest request) {
        Event event = lockDetailed(eventId);
        accessPolicy.requireCanManage(event, actor);
        requireEditable(event);
        Instant now = clock.instant();
        if (!event.getStartsAt().isAfter(now)) {
            throw new BusinessRuleException("EVENT_ALREADY_STARTED", "An event cannot be edited after it has started.");
        }
        scheduleValidator.validateEventSchedule(request.startsAt(), request.endsAt(), request.bookingOpensAt(),
                request.bookingClosesAt(), now);

        Venue venue = event.getVenue().getId().equals(request.venueId())
                ? event.getVenue() : loadActiveVenue(request.venueId());
        requireWithinVenue(request.capacity(), venue);
        long allocated = ticketCategoryRepository.sumTotalQuantity(eventId);
        if (request.capacity() < allocated) {
            throw new BusinessRuleException("CAPACITY_BELOW_ALLOCATED",
                    "Capacity cannot be lower than tickets already allocated to categories (" + allocated + ").");
        }
        String currency = request.currency() != null ? request.currency() : event.getCurrency();
        if (!currency.equals(event.getCurrency()) && allocated > 0) {
            throw new BusinessRuleException("CURRENCY_LOCKED", "Currency cannot change once ticket categories exist.");
        }

        event.setTitle(request.title().trim());
        event.setCategory(event.getCategory().getId().equals(request.categoryId())
                ? event.getCategory() : loadCategory(request.categoryId()));
        event.setVenue(venue);
        event.setCurrency(currency);
        applySchedule(event, request);

        auditService.record(AuditActions.EVENT_UPDATED, "Event", eventId, "title", event.getTitle());
        cacheService.evictAfterCommit(eventId);
        return EventMapper.toDetails(event);
    }

    @Transactional
    public EventDetailsResponse publish(UUID eventId, AppUserPrincipal actor) {
        Event event = lockDetailed(eventId);
        accessPolicy.requireCanManage(event, actor);
        requireEditable(event);
        if (!actor.isAdmin() && !event.getOrganizer().canManageEvents()) {
            throw new BusinessRuleException("ORGANIZER_NOT_ACTIVE", "Only verified, active organizers can publish events.");
        }
        if (event.isPublished()) {
            throw new ConflictException("EVENT_ALREADY_PUBLISHED", "Event is already published.");
        }
        if (ticketCategoryRepository.findByEvent_IdAndActiveTrueOrderByPriceAsc(eventId).isEmpty()) {
            throw new BusinessRuleException("NO_TICKET_CATEGORIES", "Add at least one active ticket category before publishing.");
        }
        if (!event.getEndsAt().isAfter(clock.instant())) {
            throw new BusinessRuleException("EVENT_IN_PAST", "Past events cannot be published.");
        }
        event.setPublicationStatus(PublicationStatus.PUBLISHED);
        event.setPublishedAt(clock.instant());
        auditService.record(AuditActions.EVENT_PUBLISHED, "Event", eventId);
        cacheService.evictAfterCommit(eventId);
        return EventMapper.toDetails(event);
    }

    /** Hides the event from discovery and stops new reservations; existing bookings are unaffected. */
    @Transactional
    public EventDetailsResponse unpublish(UUID eventId, AppUserPrincipal actor) {
        Event event = lockDetailed(eventId);
        accessPolicy.requireCanManage(event, actor);
        requireEditable(event);
        if (!event.isPublished()) {
            throw new ConflictException("EVENT_NOT_PUBLISHED", "Event is not published.");
        }
        event.setPublicationStatus(PublicationStatus.UNPUBLISHED);
        auditService.record(AuditActions.EVENT_UNPUBLISHED, "Event", eventId);
        cacheService.evictAfterCommit(eventId);
        return EventMapper.toDetails(event);
    }

    @Transactional(readOnly = true)
    public PageResponse<EventSummaryResponse> listManaged(AppUserPrincipal actor, EventSearchCriteria criteria,
                                                          Pageable pageable) {
        UUID forcedOrganizer = actor.isAdmin() ? null
                : accessPolicy.organizerIdOf(actor)
                .orElseThrow(() -> new com.eventsphere.exception.ForbiddenException("An organizer profile is required."));
        return PageResponse.of(eventRepository.findAll(EventSpecifications.management(criteria, forcedOrganizer), pageable),
                EventMapper::toSummary);
    }

    private Event lockDetailed(UUID eventId) {
        eventRepository.lockById(eventId).orElseThrow(() -> new NotFoundException("Event", eventId));
        return eventRepository.findDetailedById(eventId).orElseThrow(() -> new NotFoundException("Event", eventId));
    }

    private void requireEditable(Event event) {
        if (event.getStatus() != EventStatus.SCHEDULED) {
            throw new BusinessRuleException("EVENT_NOT_EDITABLE", "Event is " + event.getStatus() + " and can no longer be changed.");
        }
    }

    private void applySchedule(Event event, EventRequest request) {
        event.setDescription(request.description());
        event.setStartsAt(request.startsAt());
        event.setEndsAt(request.endsAt());
        event.setBookingOpensAt(request.bookingOpensAt());
        event.setBookingClosesAt(request.bookingClosesAt());
        event.setCapacity(request.capacity());
    }

    private static void requireWithinVenue(int capacity, Venue venue) {
        if (capacity > venue.getCapacity()) {
            throw new BusinessRuleException("CAPACITY_EXCEEDS_VENUE",
                    "Event capacity " + capacity + " exceeds venue capacity " + venue.getCapacity() + ".");
        }
    }

    private EventCategory loadCategory(UUID id) {
        return categoryRepository.findById(id).orElseThrow(() -> new NotFoundException("Event category", id));
    }

    private Venue loadActiveVenue(UUID id) {
        Venue venue = venueRepository.findById(id).orElseThrow(() -> new NotFoundException("Venue", id));
        if (!venue.isActive()) {
            throw new BusinessRuleException("VENUE_INACTIVE", "This venue is no longer available.");
        }
        return venue;
    }
}
