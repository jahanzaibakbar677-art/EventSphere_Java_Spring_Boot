package com.eventsphere.controller;

import com.eventsphere.dto.common.PageRequests;
import com.eventsphere.dto.common.PageResponse;
import com.eventsphere.dto.venue.VenueRequest;
import com.eventsphere.dto.venue.VenueResponse;
import com.eventsphere.security.AppUserPrincipal;
import com.eventsphere.service.VenueService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/venues")
@Tag(name = "Venues")
public class VenueController {

    private final VenueService venueService;

    public VenueController(VenueService venueService) {
        this.venueService = venueService;
    }

    @PostMapping
    @PreAuthorize("hasAnyRole('ADMIN', 'ORGANIZER')")
    @Operation(summary = "Create a venue (admin or organizer)")
    public ResponseEntity<VenueResponse> create(@Valid @RequestBody VenueRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(venueService.create(request));
    }

    @GetMapping
    @Operation(summary = "List venues (inactive venues only for admins)")
    public PageResponse<VenueResponse> list(@RequestParam(required = false) String city,
                                            @RequestParam(defaultValue = "false") boolean includeInactive,
                                            @RequestParam(defaultValue = "0") int page,
                                            @RequestParam(defaultValue = "20") int size,
                                            @AuthenticationPrincipal AppUserPrincipal actor) {
        boolean inactive = includeInactive && actor != null && actor.isAdmin();
        return venueService.list(city, inactive, PageRequests.of(page, size, Sort.by("name")));
    }

    @GetMapping("/{venueId}")
    public VenueResponse get(@PathVariable UUID venueId) {
        return venueService.get(venueId);
    }

    @PutMapping("/{venueId}")
    @PreAuthorize("hasRole('ADMIN')")
    public VenueResponse update(@PathVariable UUID venueId, @Valid @RequestBody VenueRequest request) {
        return venueService.update(venueId, request);
    }

    @PostMapping("/{venueId}/deactivate")
    @PreAuthorize("hasRole('ADMIN')")
    public VenueResponse deactivate(@PathVariable UUID venueId) {
        return venueService.deactivate(venueId);
    }
}
