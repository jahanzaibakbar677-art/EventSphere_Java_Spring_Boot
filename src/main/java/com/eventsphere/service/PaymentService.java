package com.eventsphere.service;

import com.eventsphere.dto.common.PageResponse;
import com.eventsphere.dto.payment.PaymentResponse;
import com.eventsphere.entity.Booking;
import com.eventsphere.entity.Event;
import com.eventsphere.entity.Payment;
import com.eventsphere.entity.Ticket;
import com.eventsphere.entity.enums.BookingStatus;
import com.eventsphere.entity.enums.NotificationType;
import com.eventsphere.entity.enums.PaymentStatus;
import com.eventsphere.exception.BadRequestException;
import com.eventsphere.exception.BusinessRuleException;
import com.eventsphere.exception.ConflictException;
import com.eventsphere.exception.NotFoundException;
import com.eventsphere.mapper.PaymentMapper;
import com.eventsphere.notification.NotificationPublisher;
import com.eventsphere.repository.BookingRepository;
import com.eventsphere.repository.PaymentRepository;
import com.eventsphere.security.AppUserPrincipal;
import com.eventsphere.service.payment.PaymentGateway;
import com.eventsphere.service.payment.PaymentGateway.SimulatedOutcome;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * Simulated payment workflow.
 * <ul>
 *   <li>Initiation is idempotent per {@code Idempotency-Key} and a booking has at most one open payment.</li>
 *   <li>Confirmation locks the booking, then the payment (same order everywhere), so it is serialised
 *       against expiry, cancellation and duplicate confirmation requests.</li>
 *   <li>Repeating a success/failure call returns the recorded outcome without side effects.</li>
 * </ul>
 */
@Service
public class PaymentService {

    private static final Pattern IDEMPOTENCY_KEY = Pattern.compile("^[A-Za-z0-9_-]{8,100}$");

    private final PaymentRepository paymentRepository;
    private final BookingRepository bookingRepository;
    private final PaymentGateway gateway;
    private final BookingLifecycle lifecycle;
    private final TicketIssuanceService ticketIssuanceService;
    private final EventAccessPolicy accessPolicy;
    private final AuditService auditService;
    private final NotificationPublisher notifications;
    private final Clock clock;

    public PaymentService(PaymentRepository paymentRepository, BookingRepository bookingRepository,
                          PaymentGateway gateway, BookingLifecycle lifecycle,
                          TicketIssuanceService ticketIssuanceService, EventAccessPolicy accessPolicy,
                          AuditService auditService, NotificationPublisher notifications, Clock clock) {
        this.paymentRepository = paymentRepository;
        this.bookingRepository = bookingRepository;
        this.gateway = gateway;
        this.lifecycle = lifecycle;
        this.ticketIssuanceService = ticketIssuanceService;
        this.accessPolicy = accessPolicy;
        this.auditService = auditService;
        this.notifications = notifications;
        this.clock = clock;
    }

    @Transactional
    public InitiationResult initiate(UUID bookingId, String idempotencyKey, AppUserPrincipal actor) {
        if (idempotencyKey == null || !IDEMPOTENCY_KEY.matcher(idempotencyKey).matches()) {
            throw new BadRequestException("INVALID_IDEMPOTENCY_KEY",
                    "Idempotency-Key header must be 8-100 characters of letters, digits, '-' or '_'.");
        }
        Optional<Payment> replay = paymentRepository.findByIdempotencyKey(idempotencyKey);
        if (replay.isPresent()) {
            Payment existing = replay.get();
            if (!existing.getBooking().getId().equals(bookingId)
                    || !existing.getBooking().getCustomer().getId().equals(actor.getId())) {
                throw new ConflictException("IDEMPOTENCY_KEY_REUSED", "This Idempotency-Key was already used for another request.");
            }
            return new InitiationResult(PaymentMapper.toResponse(existing), false);
        }

        Booking booking = bookingRepository.lockById(bookingId).orElseThrow(() -> new NotFoundException("Booking", bookingId));
        if (!booking.getCustomer().getId().equals(actor.getId())) {
            throw new NotFoundException("Booking", bookingId);
        }
        if (booking.getStatus() == BookingStatus.CONFIRMED) {
            throw new ConflictException("BOOKING_ALREADY_PAID", "This booking has already been paid.");
        }
        if (booking.getStatus() != BookingStatus.PENDING) {
            throw new BusinessRuleException("BOOKING_NOT_PAYABLE", "Booking is " + booking.getStatus() + " and cannot be paid.");
        }
        if (booking.isReservationExpired(clock.instant())) {
            throw new BusinessRuleException("RESERVATION_EXPIRED", "The reservation has expired. Please book again.");
        }
        Optional<Payment> open = paymentRepository.findFirstByBooking_IdAndStatus(bookingId, PaymentStatus.PENDING);
        if (open.isPresent()) {
            return new InitiationResult(PaymentMapper.toResponse(open.get()), false);
        }
        Payment payment = paymentRepository.save(new Payment(booking, ReferenceGenerator.payment(), idempotencyKey,
                booking.getTotalAmount(), booking.getCurrency()));
        auditService.record(AuditActions.PAYMENT_INITIATED, "Payment", payment.getId(),
                "bookingId", bookingId, "amount", payment.getAmount());
        return new InitiationResult(PaymentMapper.toResponse(payment), true);
    }

    @Transactional
    public PaymentResponse simulateSuccess(UUID paymentId, AppUserPrincipal actor) {
        Locked locked = lock(paymentId, actor);
        Payment payment = locked.payment();
        Booking booking = locked.booking();
        if (payment.getStatus() == PaymentStatus.SUCCESS) {
            return PaymentMapper.toResponse(payment); // idempotent replay: no second confirmation, no new tickets
        }
        requirePending(payment);
        Instant now = clock.instant();

        String blocker = confirmationBlocker(booking, now);
        if (blocker != null) {
            // the money is not captured; the reservation is released atomically with the failure
            payment.markFailed(null, blocker, now);
            if (booking.isPending()) {
                if (booking.isReservationExpired(now)) {
                    lifecycle.expirePending(booking, now);
                } else {
                    lifecycle.cancelPending(booking, blocker, now);
                }
            }
            auditService.record(AuditActions.PAYMENT_FAILED, "Payment", paymentId, "reason", blocker);
            notifyFailure(booking, blocker, paymentId);
            return PaymentMapper.toResponse(payment);
        }

        PaymentGateway.GatewayResult result = gateway.charge(new PaymentGateway.ChargeRequest(payment.getReference(),
                payment.getAmount(), payment.getCurrency(), SimulatedOutcome.SUCCESS, null));
        if (!result.successful()) {
            payment.markFailed(result.gatewayReference(), result.failureReason(), now);
            auditService.record(AuditActions.PAYMENT_FAILED, "Payment", paymentId, "reason", result.failureReason());
            notifyFailure(booking, result.failureReason(), paymentId);
            return PaymentMapper.toResponse(payment);
        }

        payment.markSucceeded(result.gatewayReference(), now);
        booking.confirm(now);
        List<Ticket> tickets = ticketIssuanceService.issue(booking, now);

        auditService.record(AuditActions.PAYMENT_SUCCEEDED, "Payment", paymentId, "amount", payment.getAmount(),
                "gatewayReference", result.gatewayReference());
        auditService.record(AuditActions.BOOKING_CONFIRMED, "Booking", booking.getId());
        auditService.record(AuditActions.TICKETS_ISSUED, "Booking", booking.getId(), "count", tickets.size());
        UUID customerId = booking.getCustomer().getId();
        notifications.publish(customerId, NotificationType.PAYMENT_SUCCESS, "Payment received",
                "We received " + payment.getAmount() + " " + payment.getCurrency() + " for booking "
                        + booking.getReference() + ".", paymentId);
        notifications.publish(customerId, NotificationType.BOOKING_CONFIRMED, "Booking confirmed",
                "Booking " + booking.getReference() + " for " + booking.getEvent().getTitle() + " is confirmed.",
                booking.getId());
        notifications.publish(customerId, NotificationType.TICKETS_ISSUED, "Your tickets are ready",
                tickets.size() + " ticket(s) were issued for booking " + booking.getReference() + ".", booking.getId());
        return PaymentMapper.toResponse(payment);
    }

    /**
     * Records a declined payment. The booking stays PENDING so the customer may retry with a new payment
     * until the reservation expires; the expiry job then releases the inventory.
     */
    @Transactional
    public PaymentResponse simulateFailure(UUID paymentId, String reason, AppUserPrincipal actor) {
        Locked locked = lock(paymentId, actor);
        Payment payment = locked.payment();
        if (payment.getStatus() == PaymentStatus.FAILED) {
            return PaymentMapper.toResponse(payment);
        }
        requirePending(payment);
        PaymentGateway.GatewayResult result = gateway.charge(new PaymentGateway.ChargeRequest(payment.getReference(),
                payment.getAmount(), payment.getCurrency(), SimulatedOutcome.FAILURE, reason));
        payment.markFailed(result.gatewayReference(), result.failureReason(), clock.instant());
        auditService.record(AuditActions.PAYMENT_FAILED, "Payment", paymentId, "reason", result.failureReason());
        notifyFailure(locked.booking(), result.failureReason(), paymentId);
        return PaymentMapper.toResponse(payment);
    }

    @Transactional(readOnly = true)
    public PaymentResponse get(UUID paymentId, AppUserPrincipal actor) {
        Payment payment = paymentRepository.findDetailedById(paymentId)
                .orElseThrow(() -> new NotFoundException("Payment", paymentId));
        Booking booking = payment.getBooking();
        if (!booking.getCustomer().getId().equals(actor.getId()) && !accessPolicy.canManage(booking.getEvent(), actor)) {
            throw new NotFoundException("Payment", paymentId);
        }
        return PaymentMapper.toResponse(payment);
    }

    /** Customers: own payments. Admins: all. Organizers with {@code managed=true}: payments for their events. */
    @Transactional(readOnly = true)
    public PageResponse<PaymentResponse> list(AppUserPrincipal actor, boolean managed, Pageable pageable) {
        if (managed && actor.isAdmin()) {
            return PageResponse.of(paymentRepository.findAllBy(pageable), PaymentMapper::toResponse);
        }
        if (managed) {
            UUID organizerId = accessPolicy.organizerIdOf(actor)
                    .orElseThrow(() -> new com.eventsphere.exception.ForbiddenException("An organizer profile is required."));
            return PageResponse.of(paymentRepository.findByBooking_Event_Organizer_Id(organizerId, pageable), PaymentMapper::toResponse);
        }
        return PageResponse.of(paymentRepository.findByBooking_Customer_Id(actor.getId(), pageable), PaymentMapper::toResponse);
    }

    /** Lock order: booking first, then payment — identical to expiry and cancellation paths. */
    private Locked lock(UUID paymentId, AppUserPrincipal actor) {
        UUID bookingId = paymentRepository.findBookingIdById(paymentId)
                .orElseThrow(() -> new NotFoundException("Payment", paymentId));
        Booking booking = bookingRepository.lockById(bookingId).orElseThrow(() -> new NotFoundException("Payment", paymentId));
        if (!booking.getCustomer().getId().equals(actor.getId()) && !actor.isAdmin()) {
            throw new NotFoundException("Payment", paymentId);
        }
        Payment payment = paymentRepository.lockById(paymentId).orElseThrow(() -> new NotFoundException("Payment", paymentId));
        return new Locked(booking, payment);
    }

    private static void requirePending(Payment payment) {
        if (payment.getStatus() != PaymentStatus.PENDING) {
            throw new ConflictException("PAYMENT_NOT_PENDING", "Payment is " + payment.getStatus() + ".");
        }
    }

    /** @return a reason the booking cannot be confirmed now, or null if it can */
    private static String confirmationBlocker(Booking booking, Instant now) {
        if (!booking.isPending()) {
            return "Booking is " + booking.getStatus();
        }
        if (booking.isReservationExpired(now)) {
            return "Reservation expired";
        }
        Event event = booking.getEvent();
        if (event.isCancelled()) {
            return "Event cancelled";
        }
        if (!event.isPublished()) {
            return "Event is no longer on sale";
        }
        return null;
    }

    private void notifyFailure(Booking booking, String reason, UUID paymentId) {
        notifications.publish(booking.getCustomer().getId(), NotificationType.PAYMENT_FAILED, "Payment failed",
                "Payment for booking " + booking.getReference() + " failed: " + reason + ".", paymentId);
    }

    private record Locked(Booking booking, Payment payment) {
    }

    public record InitiationResult(PaymentResponse payment, boolean created) {
    }
}
