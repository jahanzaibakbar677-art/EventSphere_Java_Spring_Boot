package com.eventsphere.service;

import com.eventsphere.dto.event.TicketCategoryRequest;
import com.eventsphere.dto.event.TicketCategoryResponse;
import com.eventsphere.entity.Event;
import com.eventsphere.entity.TicketCategory;
import com.eventsphere.entity.enums.EventStatus;
import com.eventsphere.exception.BusinessRuleException;
import com.eventsphere.exception.ConflictException;
import com.eventsphere.exception.NotFoundException;
import com.eventsphere.mapper.EventMapper;
import com.eventsphere.repository.EventRepository;
import com.eventsphere.repository.TicketCategoryRepository;
import com.eventsphere.security.AppUserPrincipal;
import com.eventsphere.validation.EventScheduleValidator;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.util.UUID;

/**
 * Ticket category management. Each operation takes a row lock on the parent event so concurrent edits
 * cannot jointly exceed event capacity. Quantity changes use an atomic UPDATE that preserves the number
 * of tickets already sold/reserved.
 */
@Service
public class TicketCategoryService {

    private final TicketCategoryRepository repository;
    private final EventRepository eventRepository;
    private final EventAccessPolicy accessPolicy;
    private final EventScheduleValidator scheduleValidator;
    private final EventCacheService cacheService;
    private final AuditService auditService;
    private final Clock clock;

    public TicketCategoryService(TicketCategoryRepository repository, EventRepository eventRepository,
                                 EventAccessPolicy accessPolicy, EventScheduleValidator scheduleValidator,
                                 EventCacheService cacheService, AuditService auditService, Clock clock) {
        this.repository = repository;
        this.eventRepository = eventRepository;
        this.accessPolicy = accessPolicy;
        this.scheduleValidator = scheduleValidator;
        this.cacheService = cacheService;
        this.auditService = auditService;
        this.clock = clock;
    }

    @Transactional
    public TicketCategoryResponse create(UUID eventId, AppUserPrincipal actor, TicketCategoryRequest request) {
        Event event = lockEditableEvent(eventId, actor);
        scheduleValidator.validateSalesWindow(request.salesStartsAt(), request.salesEndsAt(), event.getBookingClosesAt());
        String name = request.name().trim();
        if (repository.existsByEvent_IdAndNameIgnoreCase(eventId, name)) {
            throw new ConflictException("DUPLICATE_TICKET_CATEGORY", "A ticket category named '" + name + "' already exists.");
        }
        long allocated = repository.sumTotalQuantity(eventId);
        requireWithinCapacity(event, allocated + request.totalQuantity());

        TicketCategory category = new TicketCategory(event, name, request.price(), request.totalQuantity(),
                request.maxPerCustomer(), request.salesStartsAt(), request.salesEndsAt());
        category.setDescription(request.description());
        repository.save(category);
        refreshMinPrice(event);

        auditService.record(AuditActions.TICKET_CATEGORY_CREATED, "TicketCategory", category.getId(),
                "eventId", eventId, "name", name, "price", request.price(), "quantity", request.totalQuantity());
        cacheService.evictAfterCommit(eventId);
        return EventMapper.toTicketCategory(category, event.getCurrency(), clock.instant());
    }

    @Transactional
    public TicketCategoryResponse update(UUID categoryId, AppUserPrincipal actor, TicketCategoryRequest request) {
        TicketCategory existing = load(categoryId);
        UUID eventId = existing.getEvent().getId();
        Event event = lockEditableEvent(eventId, actor);
        scheduleValidator.validateSalesWindow(request.salesStartsAt(), request.salesEndsAt(), event.getBookingClosesAt());

        String name = request.name().trim();
        if (!name.equalsIgnoreCase(existing.getName()) && repository.existsByEvent_IdAndNameIgnoreCase(eventId, name)) {
            throw new ConflictException("DUPLICATE_TICKET_CATEGORY", "A ticket category named '" + name + "' already exists.");
        }
        if (request.totalQuantity() != existing.getTotalQuantity()) {
            requireWithinCapacity(event, repository.sumTotalQuantityExcluding(eventId, categoryId) + request.totalQuantity());
            // atomic: fails if the new total is below what is already sold/reserved; clears the persistence context
            if (repository.resizeTotal(categoryId, request.totalQuantity()) == 0) {
                throw new BusinessRuleException("QUANTITY_BELOW_SOLD",
                        "Total quantity cannot be lower than tickets already sold or reserved.");
            }
            existing = load(categoryId);
            event = eventRepository.findById(eventId).orElseThrow();
        }
        existing.setName(name);
        existing.setDescription(request.description());
        existing.setPrice(request.price());
        existing.setMaxPerCustomer(request.maxPerCustomer());
        existing.setSalesStartsAt(request.salesStartsAt());
        existing.setSalesEndsAt(request.salesEndsAt());
        repository.saveAndFlush(existing);
        refreshMinPrice(event);

        auditService.record(AuditActions.TICKET_CATEGORY_UPDATED, "TicketCategory", categoryId,
                "eventId", eventId, "price", request.price(), "quantity", request.totalQuantity());
        cacheService.evictAfterCommit(eventId);
        return EventMapper.toTicketCategory(existing, event.getCurrency(), clock.instant());
    }

    /** Soft delete: stops new sales; existing bookings and tickets remain valid. */
    @Transactional
    public TicketCategoryResponse deactivate(UUID categoryId, AppUserPrincipal actor) {
        TicketCategory category = load(categoryId);
        Event event = lockEditableEvent(category.getEvent().getId(), actor);
        if (!category.isActive()) {
            throw new ConflictException("TICKET_CATEGORY_INACTIVE", "Ticket category is already inactive.");
        }
        category.setActive(false);
        repository.saveAndFlush(category);
        refreshMinPrice(event);
        auditService.record(AuditActions.TICKET_CATEGORY_DEACTIVATED, "TicketCategory", categoryId,
                "eventId", event.getId());
        cacheService.evictAfterCommit(event.getId());
        return EventMapper.toTicketCategory(category, event.getCurrency(), clock.instant());
    }

    private Event lockEditableEvent(UUID eventId, AppUserPrincipal actor) {
        Event event = eventRepository.lockById(eventId).orElseThrow(() -> new NotFoundException("Event", eventId));
        accessPolicy.requireCanManage(event, actor);
        if (event.getStatus() != EventStatus.SCHEDULED) {
            throw new BusinessRuleException("EVENT_NOT_EDITABLE", "Ticket categories cannot change on a " + event.getStatus() + " event.");
        }
        return event;
    }

    private void refreshMinPrice(Event event) {
        event.setMinPrice(eventRepository.findMinActivePrice(event.getId()).orElse(null));
    }

    private static void requireWithinCapacity(Event event, long totalAllocated) {
        if (totalAllocated > event.getCapacity()) {
            throw new BusinessRuleException("CAPACITY_EXCEEDED",
                    "Ticket categories would allocate " + totalAllocated + " tickets but event capacity is "
                            + event.getCapacity() + ".");
        }
    }

    private TicketCategory load(UUID categoryId) {
        return repository.findById(categoryId).orElseThrow(() -> new NotFoundException("Ticket category", categoryId));
    }
}
