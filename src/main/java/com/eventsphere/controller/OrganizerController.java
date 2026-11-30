package com.eventsphere.controller;

import com.eventsphere.dto.common.PageRequests;
import com.eventsphere.dto.common.PageResponse;
import com.eventsphere.dto.organizer.OrganizerDecisionRequest;
import com.eventsphere.dto.organizer.OrganizerRequest;
import com.eventsphere.dto.organizer.OrganizerResponse;
import com.eventsphere.entity.enums.VerificationStatus;
import com.eventsphere.security.AppUserPrincipal;
import com.eventsphere.service.OrganizerService;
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
@RequestMapping("/api/v1/organizers")
@Tag(name = "Organizers")
public class OrganizerController {

    private final OrganizerService organizerService;

    public OrganizerController(OrganizerService organizerService) {
        this.organizerService = organizerService;
    }

    @PostMapping
    @Operation(summary = "Apply to become an organizer (requires admin approval)")
    public ResponseEntity<OrganizerResponse> apply(@Valid @RequestBody OrganizerRequest request,
                                                   @AuthenticationPrincipal AppUserPrincipal actor) {
        return ResponseEntity.status(HttpStatus.CREATED).body(organizerService.apply(actor, request));
    }

    @GetMapping("/me")
    @Operation(summary = "Own organizer profile")
    public OrganizerResponse mine(@AuthenticationPrincipal AppUserPrincipal actor) {
        return organizerService.getMine(actor);
    }

    @GetMapping
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "List organizers (admin)")
    public PageResponse<OrganizerResponse> list(@RequestParam(required = false) VerificationStatus status,
                                                @RequestParam(defaultValue = "0") int page,
                                                @RequestParam(defaultValue = "20") int size) {
        return organizerService.list(status, PageRequests.of(page, size, Sort.by(Sort.Direction.DESC, "createdAt")));
    }

    @GetMapping("/{organizerId}")
    public OrganizerResponse get(@PathVariable UUID organizerId, @AuthenticationPrincipal AppUserPrincipal actor) {
        return organizerService.get(organizerId, actor);
    }

    @PutMapping("/{organizerId}")
    @Operation(summary = "Update organizer business profile (owner or admin)")
    public OrganizerResponse update(@PathVariable UUID organizerId, @Valid @RequestBody OrganizerRequest request,
                                    @AuthenticationPrincipal AppUserPrincipal actor) {
        return organizerService.update(organizerId, actor, request);
    }

    @PostMapping("/{organizerId}/verification")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Approve or reject an organizer application (admin)")
    public OrganizerResponse decide(@PathVariable UUID organizerId, @Valid @RequestBody OrganizerDecisionRequest request) {
        return organizerService.decide(organizerId, request.approve(), request.note());
    }

    @PostMapping("/{organizerId}/suspend")
    @PreAuthorize("hasRole('ADMIN')")
    public OrganizerResponse suspend(@PathVariable UUID organizerId) {
        return organizerService.setActive(organizerId, false);
    }

    @PostMapping("/{organizerId}/activate")
    @PreAuthorize("hasRole('ADMIN')")
    public OrganizerResponse activate(@PathVariable UUID organizerId) {
        return organizerService.setActive(organizerId, true);
    }
}
