package com.eventsphere.controller;

import com.eventsphere.dto.common.PageRequests;
import com.eventsphere.dto.common.PageResponse;
import com.eventsphere.dto.refund.CreateRefundRequest;
import com.eventsphere.dto.refund.RefundDecisionRequest;
import com.eventsphere.dto.refund.RefundResponse;
import com.eventsphere.entity.enums.RefundStatus;
import com.eventsphere.security.AppUserPrincipal;
import com.eventsphere.service.RefundService;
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
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/refunds")
@Tag(name = "Refunds")
public class RefundController {

    private final RefundService refundService;

    public RefundController(RefundService refundService) {
        this.refundService = refundService;
    }

    @PostMapping
    @Operation(summary = "Request a refund for a confirmed booking")
    public ResponseEntity<RefundResponse> request(@Valid @RequestBody CreateRefundRequest request,
                                                  @AuthenticationPrincipal AppUserPrincipal actor) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(refundService.request(request.bookingId(), request.reason(), actor));
    }

    @GetMapping
    @Operation(summary = "Refund history (managed=true: admin all / organizer own events)")
    public PageResponse<RefundResponse> list(@RequestParam(defaultValue = "false") boolean managed,
                                             @RequestParam(required = false) RefundStatus status,
                                             @RequestParam(defaultValue = "0") int page,
                                             @RequestParam(defaultValue = "20") int size,
                                             @AuthenticationPrincipal AppUserPrincipal actor) {
        return refundService.list(actor, managed, status,
                PageRequests.of(page, size, Sort.by(Sort.Direction.DESC, "requestedAt")));
    }

    @GetMapping("/{refundId}")
    public RefundResponse get(@PathVariable UUID refundId, @AuthenticationPrincipal AppUserPrincipal actor) {
        return refundService.get(refundId, actor);
    }

    @PostMapping("/{refundId}/approve")
    @PreAuthorize("hasAnyRole('ORGANIZER', 'ADMIN')")
    public RefundResponse approve(@PathVariable UUID refundId, @Valid @RequestBody(required = false) RefundDecisionRequest request,
                                  @AuthenticationPrincipal AppUserPrincipal actor) {
        return refundService.approve(refundId, request != null ? request.note() : null, actor);
    }

    @PostMapping("/{refundId}/reject")
    @PreAuthorize("hasAnyRole('ORGANIZER', 'ADMIN')")
    public RefundResponse reject(@PathVariable UUID refundId, @Valid @RequestBody(required = false) RefundDecisionRequest request,
                                 @AuthenticationPrincipal AppUserPrincipal actor) {
        return refundService.reject(refundId, request != null ? request.note() : null, actor);
    }

    @PostMapping("/{refundId}/process")
    @PreAuthorize("hasAnyRole('ORGANIZER', 'ADMIN')")
    @Operation(summary = "Execute an approved refund (simulated): refunds payment, invalidates tickets")
    public RefundResponse process(@PathVariable UUID refundId, @AuthenticationPrincipal AppUserPrincipal actor) {
        return refundService.process(refundId, actor);
    }
}
