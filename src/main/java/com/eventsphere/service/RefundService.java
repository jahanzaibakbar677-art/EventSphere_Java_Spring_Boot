package com.eventsphere.service;

import com.eventsphere.dto.common.PageResponse;
import com.eventsphere.dto.refund.RefundResponse;
import com.eventsphere.entity.Booking;
import com.eventsphere.entity.Payment;
import com.eventsphere.entity.Refund;
import com.eventsphere.entity.enums.BookingStatus;
import com.eventsphere.entity.enums.NotificationType;
import com.eventsphere.entity.enums.PaymentStatus;
import com.eventsphere.entity.enums.RefundStatus;
import com.eventsphere.entity.enums.TicketStatus;
import com.eventsphere.exception.BusinessRuleException;
import com.eventsphere.exception.ConflictException;
import com.eventsphere.exception.ForbiddenException;
import com.eventsphere.exception.NotFoundException;
import com.eventsphere.mapper.RefundMapper;
import com.eventsphere.notification.NotificationPublisher;
import com.eventsphere.repository.BookingRepository;
import com.eventsphere.repository.PaymentRepository;
import com.eventsphere.repository.RefundRepository;
import com.eventsphere.repository.TicketRepository;
import com.eventsphere.security.AppUserPrincipal;
import com.eventsphere.service.payment.PaymentGateway;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.EnumSet;
import java.util.UUID;

/**
 * Refund workflow: REQUESTED -> APPROVED -> PROCESSED, or REQUESTED -> REJECTED.
 * Processing refunds the payment, marks the booking REFUNDED, invalidates its tickets and (for events
 * that still go ahead) returns the seats to inventory — all in one transaction. A partial unique index
 * guarantees at most one live refund per payment.
 */
@Service
public class RefundService {

    private final RefundRepository refundRepository;
    private final BookingRepository bookingRepository;
    private final PaymentRepository paymentRepository;
    private final TicketRepository ticketRepository;
    private final InventoryService inventoryService;
    private final PaymentGateway gateway;
    private final EventAccessPolicy accessPolicy;
    private final AuditService auditService;
    private final NotificationPublisher notifications;
    private final Clock clock;

    public RefundService(RefundRepository refundRepository, BookingRepository bookingRepository,
                         PaymentRepository paymentRepository, TicketRepository ticketRepository,
                         InventoryService inventoryService, PaymentGateway gateway, EventAccessPolicy accessPolicy,
                         AuditService auditService, NotificationPublisher notifications, Clock clock) {
        this.refundRepository = refundRepository;
        this.bookingRepository = bookingRepository;
        this.paymentRepository = paymentRepository;
        this.ticketRepository = ticketRepository;
        this.inventoryService = inventoryService;
        this.gateway = gateway;
        this.accessPolicy = accessPolicy;
        this.auditService = auditService;
        this.notifications = notifications;
        this.clock = clock;
    }

    @Transactional
    public RefundResponse request(UUID bookingId, String reason, AppUserPrincipal actor) {
        Booking booking = bookingRepository.lockById(bookingId).orElseThrow(() -> new NotFoundException("Booking", bookingId));
        if (!booking.getCustomer().getId().equals(actor.getId()) && !actor.isAdmin()) {
            throw new NotFoundException("Booking", bookingId);
        }
        Instant now = clock.instant();
        if (booking.getStatus() != BookingStatus.CONFIRMED) {
            throw new BusinessRuleException("BOOKING_NOT_REFUNDABLE", "Only confirmed bookings can be refunded (booking is "
                    + booking.getStatus() + ").");
        }
        if (!booking.getEvent().getStartsAt().isAfter(now)) {
            throw new BusinessRuleException("EVENT_ALREADY_STARTED", "Refunds must be requested before the event starts.");
        }
        if (ticketRepository.countByBooking_IdAndStatus(bookingId, TicketStatus.USED) > 0) {
            throw new BusinessRuleException("TICKET_ALREADY_USED", "Bookings with checked-in tickets cannot be refunded.");
        }
        Payment payment = paymentRepository.findFirstByBooking_IdAndStatus(bookingId, PaymentStatus.SUCCESS)
                .orElseThrow(() -> new BusinessRuleException("NO_CAPTURED_PAYMENT", "No captured payment found for this booking."));
        if (refundRepository.existsByPayment_IdAndStatusNot(payment.getId(), RefundStatus.REJECTED)) {
            throw new ConflictException("REFUND_ALREADY_EXISTS", "A refund for this booking is already in progress or completed.");
        }
        Refund refund = refundRepository.save(new Refund(payment, reason.trim(), actor.getId(), now));
        auditService.record(AuditActions.REFUND_REQUESTED, "Refund", refund.getId(), "bookingId", bookingId,
                "amount", refund.getAmount());
        notifyCustomer(booking, refund, "Refund requested", "We received your refund request for booking "
                + booking.getReference() + ".");
        return RefundMapper.toResponse(refund);
    }

    @Transactional
    public RefundResponse approve(UUID refundId, String note, AppUserPrincipal actor) {
        Refund refund = lockForDecision(refundId, actor);
        requireStatus(refund, RefundStatus.REQUESTED);
        refund.approve(actor.getId(), note, clock.instant());
        auditService.record(AuditActions.REFUND_APPROVED, "Refund", refundId, "note", note);
        notifyCustomer(refund.getBooking(), refund, "Refund approved", "Your refund for booking "
                + refund.getBooking().getReference() + " was approved.");
        return RefundMapper.toResponse(refund);
    }

    @Transactional
    public RefundResponse reject(UUID refundId, String note, AppUserPrincipal actor) {
        Refund refund = lockForDecision(refundId, actor);
        requireStatus(refund, RefundStatus.REQUESTED);
        refund.reject(actor.getId(), note, clock.instant());
        auditService.record(AuditActions.REFUND_REJECTED, "Refund", refundId, "note", note);
        notifyCustomer(refund.getBooking(), refund, "Refund rejected", "Your refund for booking "
                + refund.getBooking().getReference() + " was rejected." + (note != null ? " Reason: " + note : ""));
        return RefundMapper.toResponse(refund);
    }

    /** Executes an APPROVED refund. Lock order: booking -> refund -> payment. */
    @Transactional
    public RefundResponse process(UUID refundId, AppUserPrincipal actor) {
        UUID bookingId = refundRepository.findBookingIdById(refundId).orElseThrow(() -> new NotFoundException("Refund", refundId));
        Booking booking = bookingRepository.lockById(bookingId).orElseThrow();
        Refund refund = lockForDecision(refundId, actor);
        if (refund.getStatus() == RefundStatus.PROCESSED) {
            throw new ConflictException("REFUND_ALREADY_PROCESSED", "This refund has already been processed.");
        }
        requireStatus(refund, RefundStatus.APPROVED);
        execute(refund, booking, true);
        return RefundMapper.toResponse(refund);
    }

    /**
     * Used by event cancellation (caller holds the booking lock): approves and processes a full refund
     * automatically, reusing any refund the customer already requested.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public void refundForCancelledEvent(Booking booking, UUID actorId) {
        Payment payment = paymentRepository.findFirstByBooking_IdAndStatus(booking.getId(), PaymentStatus.SUCCESS).orElse(null);
        if (payment == null) {
            return;
        }
        Instant now = clock.instant();
        Refund refund = refundRepository.findFirstByPayment_IdAndStatusIn(payment.getId(),
                        EnumSet.of(RefundStatus.REQUESTED, RefundStatus.APPROVED))
                .orElseGet(() -> refundRepository.save(new Refund(payment, "Event cancelled", actorId, now)));
        if (refund.getStatus() == RefundStatus.REQUESTED) {
            refund.approve(actorId, "Automatic refund: event cancelled", now);
        }
        execute(refund, booking, false);
    }

    @Transactional(readOnly = true)
    public RefundResponse get(UUID refundId, AppUserPrincipal actor) {
        Refund refund = refundRepository.findDetailedById(refundId).orElseThrow(() -> new NotFoundException("Refund", refundId));
        boolean requester = refund.getBooking().getCustomer().getId().equals(actor.getId());
        if (!requester && !accessPolicy.canManage(refund.getBooking().getEvent(), actor)) {
            throw new NotFoundException("Refund", refundId);
        }
        return RefundMapper.toResponse(refund);
    }

    /** Customers: own refunds. {@code managed=true}: admins see all, organizers see their events'. */
    @Transactional(readOnly = true)
    public PageResponse<RefundResponse> list(AppUserPrincipal actor, boolean managed, RefundStatus status, Pageable pageable) {
        if (managed && actor.isAdmin()) {
            var page = status != null ? refundRepository.findByStatus(status, pageable) : refundRepository.findAllBy(pageable);
            return PageResponse.of(page, RefundMapper::toResponse);
        }
        if (managed) {
            UUID organizerId = accessPolicy.organizerIdOf(actor)
                    .orElseThrow(() -> new ForbiddenException("An organizer profile is required."));
            return PageResponse.of(refundRepository.findByBooking_Event_Organizer_Id(organizerId, pageable), RefundMapper::toResponse);
        }
        return PageResponse.of(refundRepository.findByBooking_Customer_Id(actor.getId(), pageable), RefundMapper::toResponse);
    }

    private void execute(Refund refund, Booking booking, boolean releaseInventory) {
        Instant now = clock.instant();
        Payment payment = paymentRepository.lockById(refund.getPayment().getId()).orElseThrow();
        gateway.refund(new PaymentGateway.RefundRequest(payment.getReference(), payment.getGatewayReference(),
                refund.getAmount(), payment.getCurrency()));
        refund.markProcessed(now);
        payment.markRefunded();
        booking.markRefunded();
        int invalidated = ticketRepository.invalidateValidTickets(booking.getId(), TicketStatus.REFUNDED);
        if (releaseInventory) {
            inventoryService.release(booking);
        }
        auditService.record(AuditActions.REFUND_PROCESSED, "Refund", refund.getId(), "bookingId", booking.getId(),
                "amount", refund.getAmount(), "ticketsInvalidated", invalidated);
        notifyCustomer(booking, refund, "Refund processed", "A refund of " + refund.getAmount() + " "
                + payment.getCurrency() + " for booking " + booking.getReference() + " has been processed.");
    }

    private Refund lockForDecision(UUID refundId, AppUserPrincipal actor) {
        Refund refund = refundRepository.lockById(refundId).orElseThrow(() -> new NotFoundException("Refund", refundId));
        if (!accessPolicy.canManage(refund.getBooking().getEvent(), actor)) {
            throw new ForbiddenException("Only administrators or the event organizer can decide on this refund.");
        }
        return refund;
    }

    private static void requireStatus(Refund refund, RefundStatus expected) {
        if (refund.getStatus() != expected) {
            throw new ConflictException("INVALID_REFUND_STATE", "Refund is " + refund.getStatus() + ", expected " + expected + ".");
        }
    }

    private void notifyCustomer(Booking booking, Refund refund, String title, String message) {
        notifications.publish(booking.getCustomer().getId(), NotificationType.REFUND_UPDATE, title, message, refund.getId());
    }
}
