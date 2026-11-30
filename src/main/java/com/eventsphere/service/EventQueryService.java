package com.eventsphere.service;

import com.eventsphere.dto.common.PageResponse;
import com.eventsphere.dto.event.EventDetailsResponse;
import com.eventsphere.dto.event.EventSearchCriteria;
import com.eventsphere.dto.event.EventSummaryResponse;
import com.eventsphere.dto.event.EventWithTicketsResponse;
import com.eventsphere.dto.event.TicketCategoryResponse;
import com.eventsphere.entity.Event;
import com.eventsphere.entity.TicketCategory;
import com.eventsphere.exception.NotFoundException;
import com.eventsphere.mapper.EventMapper;
import com.eventsphere.repository.EventRepository;
import com.eventsphere.repository.TicketCategoryRepository;
import com.eventsphere.security.AppUserPrincipal;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Read side for customers and anonymous visitors. */
@Service
public class EventQueryService {

    private final EventRepository eventRepository;
    private final TicketCategoryRepository ticketCategoryRepository;
    private final EventCacheService cacheService;
    private final EventAccessPolicy accessPolicy;
    private final Clock clock;

    public EventQueryService(EventRepository eventRepository, TicketCategoryRepository ticketCategoryRepository,
                             EventCacheService cacheService, EventAccessPolicy accessPolicy, Clock clock) {
        this.eventRepository = eventRepository;
        this.ticketCategoryRepository = ticketCategoryRepository;
        this.cacheService = cacheService;
        this.accessPolicy = accessPolicy;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public PageResponse<EventSummaryResponse> search(EventSearchCriteria criteria, Pageable pageable) {
        return PageResponse.of(eventRepository.findAll(EventSpecifications.publicDiscovery(criteria), pageable),
                EventMapper::toSummary);
    }

    /**
     * Owners/admins get a live, uncached view including drafts and inactive categories. Everyone else
     * gets cached static details (published events only) plus live availability of active categories.
     */
    @Transactional(readOnly = true)
    public EventWithTicketsResponse get(UUID eventId, AppUserPrincipal actor) {
        Instant now = clock.instant();
        if (actor != null) {
            Event event = eventRepository.findDetailedById(eventId).orElseThrow(() -> new NotFoundException("Event", eventId));
            if (accessPolicy.canManage(event, actor)) {
                List<TicketCategory> all = ticketCategoryRepository.findByEvent_IdOrderByPriceAsc(eventId);
                return new EventWithTicketsResponse(EventMapper.toDetails(event), map(all, event.getCurrency(), now),
                        event.isBookable(now));
            }
        }
        EventDetailsResponse details = cacheService.getPublishedDetails(eventId);
        List<TicketCategory> active = ticketCategoryRepository.findByEvent_IdAndActiveTrueOrderByPriceAsc(eventId);
        boolean open = details.status() == com.eventsphere.entity.enums.EventStatus.SCHEDULED
                && !now.isBefore(details.bookingOpensAt()) && now.isBefore(details.bookingClosesAt());
        return new EventWithTicketsResponse(details, map(active, details.currency(), now), open);
    }

    @Transactional(readOnly = true)
    public List<TicketCategoryResponse> ticketCategories(UUID eventId, AppUserPrincipal actor) {
        return get(eventId, actor).ticketCategories();
    }

    private static List<TicketCategoryResponse> map(List<TicketCategory> categories, String currency, Instant now) {
        return categories.stream().map(tc -> EventMapper.toTicketCategory(tc, currency, now)).toList();
    }
}
