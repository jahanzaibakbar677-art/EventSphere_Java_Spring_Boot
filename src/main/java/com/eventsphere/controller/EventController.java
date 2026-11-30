package com.eventsphere.controller;

import com.eventsphere.dto.common.PageRequests;
import com.eventsphere.dto.common.PageResponse;
import com.eventsphere.dto.event.CancelEventRequest;
import com.eventsphere.dto.event.EventCategoryResponse;
import com.eventsphere.dto.event.EventDetailsResponse;
import com.eventsphere.dto.event.EventRequest;
import com.eventsphere.dto.event.EventSearchCriteria;
import com.eventsphere.dto.event.EventSummaryResponse;
import com.eventsphere.dto.event.EventWithTicketsResponse;
import com.eventsphere.security.AppUserPrincipal;
import com.eventsphere.service.EventCancellationService;
import com.eventsphere.service.EventCategoryService;
import com.eventsphere.service.EventQueryService;
import com.eventsphere.service.EventService;
import com.eventsphere.service.EventSpecifications;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@Tag(name = "Events")
public class EventController {

    private final EventService eventService;
    private final EventQueryService queryService;
    private final EventCancellationService cancellationService;
    private final EventCategoryService categoryService;

    public EventController(EventService eventService, EventQueryService queryService,
                           EventCancellationService cancellationService, EventCategoryService categoryService) {
        this.eventService = eventService;
        this.queryService = queryService;
        this.cancellationService = cancellationService;
        this.categoryService = categoryService;
    }

    // ------------------------------------------------------------------ public discovery

    @GetMapping("/api/v1/events")
    @Operation(summary = "Discover published events",
            description = "Filters: q (title), category (code), city, from/to (ISO-8601 start range), minPrice/maxPrice "
                    + "(starting price), organizerId. sort: date | -date | price | -price | title | -title")
    public PageResponse<EventSummaryResponse> search(@ParameterObject @ModelAttribute EventSearchCriteria criteria,
                                                     @RequestParam(required = false) String sort,
                                                     @RequestParam(defaultValue = "0") int page,
                                                     @RequestParam(defaultValue = "20") int size) {
        return queryService.search(criteria, PageRequests.of(page, size, EventSpecifications.sort(sort)));
    }

    @GetMapping("/api/v1/events/{eventId}")
    @Operation(summary = "Event details with live ticket availability")
    public EventWithTicketsResponse get(@PathVariable UUID eventId, @AuthenticationPrincipal AppUserPrincipal actor) {
        return queryService.get(eventId, actor);
    }

    @GetMapping("/api/v1/event-categories")
    @Operation(summary = "Event categories")
    public List<EventCategoryResponse> categories() {
        return categoryService.listAll();
    }

    // ------------------------------------------------------------------ management

    @PostMapping("/api/v1/events")
    @PreAuthorize("hasRole('ORGANIZER')")
    @Operation(summary = "Create an event (verified organizers)")
    public ResponseEntity<EventDetailsResponse> create(@Valid @RequestBody EventRequest request,
                                                       @AuthenticationPrincipal AppUserPrincipal actor) {
        return ResponseEntity.status(HttpStatus.CREATED).body(eventService.create(actor, request));
    }

    @PutMapping("/api/v1/events/{eventId}")
    @PreAuthorize("hasAnyRole('ORGANIZER', 'ADMIN')")
    @Operation(summary = "Update an event (owner or admin)")
    public EventDetailsResponse update(@PathVariable UUID eventId, @Valid @RequestBody EventRequest request,
                                       @AuthenticationPrincipal AppUserPrincipal actor) {
        return eventService.update(eventId, actor, request);
    }

    @PostMapping("/api/v1/events/{eventId}/publish")
    @PreAuthorize("hasAnyRole('ORGANIZER', 'ADMIN')")
    public EventDetailsResponse publish(@PathVariable UUID eventId, @AuthenticationPrincipal AppUserPrincipal actor) {
        return eventService.publish(eventId, actor);
    }

    @PostMapping("/api/v1/events/{eventId}/unpublish")
    @PreAuthorize("hasAnyRole('ORGANIZER', 'ADMIN')")
    public EventDetailsResponse unpublish(@PathVariable UUID eventId, @AuthenticationPrincipal AppUserPrincipal actor) {
        return eventService.unpublish(eventId, actor);
    }

    @PostMapping("/api/v1/events/{eventId}/cancel")
    @PreAuthorize("hasAnyRole('ORGANIZER', 'ADMIN')")
    @Operation(summary = "Cancel an event: cancels reservations and refunds paid bookings")
    public EventDetailsResponse cancel(@PathVariable UUID eventId, @Valid @RequestBody CancelEventRequest request,
                                       @AuthenticationPrincipal AppUserPrincipal actor) {
        return cancellationService.cancel(eventId, request.reason(), actor);
    }

    @GetMapping("/api/v1/manage/events")
    @PreAuthorize("hasAnyRole('ORGANIZER', 'ADMIN')")
    @Operation(summary = "Events I manage (organizers: own, admins: all) including drafts")
    public PageResponse<EventSummaryResponse> managed(@ParameterObject @ModelAttribute EventSearchCriteria criteria,
                                                      @Parameter(description = "date | -date | price | -price | title | -created")
                                                      @RequestParam(required = false) String sort,
                                                      @RequestParam(defaultValue = "0") int page,
                                                      @RequestParam(defaultValue = "20") int size,
                                                      @AuthenticationPrincipal AppUserPrincipal actor) {
        return eventService.listManaged(actor, criteria, PageRequests.of(page, size, EventSpecifications.sort(sort)));
    }
}
