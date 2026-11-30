package com.eventsphere.controller;

import com.eventsphere.dto.event.TicketCategoryRequest;
import com.eventsphere.dto.event.TicketCategoryResponse;
import com.eventsphere.security.AppUserPrincipal;
import com.eventsphere.service.EventQueryService;
import com.eventsphere.service.TicketCategoryService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@Tag(name = "Ticket categories")
public class TicketCategoryController {

    private final TicketCategoryService service;
    private final EventQueryService queryService;

    public TicketCategoryController(TicketCategoryService service, EventQueryService queryService) {
        this.service = service;
        this.queryService = queryService;
    }

    @PostMapping("/api/v1/events/{eventId}/ticket-categories")
    @PreAuthorize("hasAnyRole('ORGANIZER', 'ADMIN')")
    public ResponseEntity<TicketCategoryResponse> create(@PathVariable UUID eventId,
                                                         @Valid @RequestBody TicketCategoryRequest request,
                                                         @AuthenticationPrincipal AppUserPrincipal actor) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.create(eventId, actor, request));
    }

    @GetMapping("/api/v1/events/{eventId}/ticket-categories")
    @Operation(summary = "Ticket categories with live availability (owners also see inactive ones)")
    public List<TicketCategoryResponse> list(@PathVariable UUID eventId, @AuthenticationPrincipal AppUserPrincipal actor) {
        return queryService.ticketCategories(eventId, actor);
    }

    @PutMapping("/api/v1/ticket-categories/{categoryId}")
    @PreAuthorize("hasAnyRole('ORGANIZER', 'ADMIN')")
    public TicketCategoryResponse update(@PathVariable UUID categoryId, @Valid @RequestBody TicketCategoryRequest request,
                                         @AuthenticationPrincipal AppUserPrincipal actor) {
        return service.update(categoryId, actor, request);
    }

    @DeleteMapping("/api/v1/ticket-categories/{categoryId}")
    @PreAuthorize("hasAnyRole('ORGANIZER', 'ADMIN')")
    @Operation(summary = "Deactivate a ticket category (soft delete; existing tickets stay valid)")
    public TicketCategoryResponse deactivate(@PathVariable UUID categoryId, @AuthenticationPrincipal AppUserPrincipal actor) {
        return service.deactivate(categoryId, actor);
    }
}
