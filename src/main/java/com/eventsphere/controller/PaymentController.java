package com.eventsphere.controller;

import com.eventsphere.dto.common.PageRequests;
import com.eventsphere.dto.common.PageResponse;
import com.eventsphere.dto.payment.InitiatePaymentRequest;
import com.eventsphere.dto.payment.PaymentResponse;
import com.eventsphere.dto.payment.SimulateFailureRequest;
import com.eventsphere.security.AppUserPrincipal;
import com.eventsphere.service.PaymentService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/payments")
@Tag(name = "Payments (simulated)")
public class PaymentController {

    private final PaymentService paymentService;

    public PaymentController(PaymentService paymentService) {
        this.paymentService = paymentService;
    }

    @PostMapping
    @Operation(summary = "Start a payment for a pending booking",
            description = "Requires an Idempotency-Key header. Replaying the same key returns the original payment (200).")
    public ResponseEntity<PaymentResponse> initiate(@Valid @RequestBody InitiatePaymentRequest request,
                                                    @RequestHeader("Idempotency-Key") String idempotencyKey,
                                                    @AuthenticationPrincipal AppUserPrincipal actor) {
        PaymentService.InitiationResult result = paymentService.initiate(request.bookingId(), idempotencyKey, actor);
        return ResponseEntity.status(result.created() ? HttpStatus.CREATED : HttpStatus.OK).body(result.payment());
    }

    @GetMapping
    @Operation(summary = "Payment history (managed=true: admin all / organizer own events)")
    public PageResponse<PaymentResponse> list(@RequestParam(defaultValue = "false") boolean managed,
                                              @RequestParam(defaultValue = "0") int page,
                                              @RequestParam(defaultValue = "20") int size,
                                              @AuthenticationPrincipal AppUserPrincipal actor) {
        return paymentService.list(actor, managed, PageRequests.of(page, size, Sort.by(Sort.Direction.DESC, "createdAt")));
    }

    @GetMapping("/{paymentId}")
    public PaymentResponse get(@PathVariable UUID paymentId, @AuthenticationPrincipal AppUserPrincipal actor) {
        return paymentService.get(paymentId, actor);
    }

    @PostMapping("/{paymentId}/simulate-success")
    @Operation(summary = "Simulate an approved charge: confirms the booking and issues tickets (idempotent)")
    public PaymentResponse simulateSuccess(@PathVariable UUID paymentId, @AuthenticationPrincipal AppUserPrincipal actor) {
        return paymentService.simulateSuccess(paymentId, actor);
    }

    @PostMapping("/{paymentId}/simulate-failure")
    @Operation(summary = "Simulate a declined charge (booking stays pending until it expires)")
    public PaymentResponse simulateFailure(@PathVariable UUID paymentId,
                                           @Valid @RequestBody(required = false) SimulateFailureRequest request,
                                           @AuthenticationPrincipal AppUserPrincipal actor) {
        return paymentService.simulateFailure(paymentId, request != null ? request.reason() : null, actor);
    }
}
