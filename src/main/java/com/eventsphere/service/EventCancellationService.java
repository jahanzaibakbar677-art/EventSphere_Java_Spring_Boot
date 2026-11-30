package com.eventsphere.service;

import com.eventsphere.dto.event.EventDetailsResponse;
import com.eventsphere.entity.Booking;
import com.eventsphere.entity.Event;
import com.eventsphere.entity.enums.BookingStatus;
import com.eventsphere.entity.enums.EventStatus;
import com.eventsphere.entity.enums.NotificationType;
import com.eventsphere.exception.ConflictException;
import com.eventsphere.exception.NotFoundException;
import com.eventsphere.mapper.EventMapper;
import com.eventsphere.notification.NotificationPublisher;
import com.eventsphere.repository.BookingRepository;
import com.eventsphere.repository.EventRepository;
import com.eventsphere.security.AppUserPrincipal;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Cancels an event and settles every affected booking in the same transaction: unpaid reservations are
 * cancelled (inventory released, open payments failed) and paid bookings are automatically refunded
 * (tickets invalidated). Either everything is applied or nothing is.
 */
@Service
public class EventCancellationService {

    private final EventRepository eventRepository;
    private final BookingRepository bookingRepository;
    private final BookingLifecycle lifecycle;
    private final RefundService refundService;
    private final EventAccessPolicy accessPolicy;
    private final EventCacheService cacheService;
    private final AuditService auditService;
    private final NotificationPublisher notifications;
    private final Clock clock;

    public EventCancellationService(EventRepository eventRepository, BookingRepository bookingRepository,
                                    BookingLifecycle lifecycle, RefundService refundService,
                                    EventAccessPolicy accessPolicy, EventCacheService cacheService,
                                    AuditService auditService, NotificationPublisher notifications, Clock clock) {
        this.eventRepository = eventRepository;
        this.bookingRepository = bookingRepository;
        this.lifecycle = lifecycle;
        this.refundService = refundService;
        this.accessPolicy = accessPolicy;
        this.cacheService = cacheService;
        this.auditService = auditService;
        this.notifications = notifications;
        this.clock = clock;
    }

    @Transactional
    public EventDetailsResponse cancel(UUID eventId, String reason, AppUserPrincipal actor) {
        Event event = eventRepository.lockById(eventId).orElseThrow(() -> new NotFoundException("Event", eventId));
        accessPolicy.requireCanManage(event, actor);
        if (event.isCancelled()) {
            throw new ConflictException("EVENT_ALREADY_CANCELLED", "Event is already cancelled.");
        }
        if (event.getStatus() == EventStatus.COMPLETED) {
            throw new ConflictException("EVENT_COMPLETED", "Completed events cannot be cancelled.");
        }
        Instant now = clock.instant();
        event.setStatus(EventStatus.CANCELLED);
        event.setCancelledAt(now);
        event.setCancellationReason(reason);

        Set<UUID> affectedCustomers = new HashSet<>();
        int cancelledReservations = 0;
        int refundedBookings = 0;
        List<UUID> bookingIds = bookingRepository.findIdsByEventAndStatusIn(eventId,
                EnumSet.of(BookingStatus.PENDING, BookingStatus.CONFIRMED));
        for (UUID bookingId : bookingIds.stream().sorted().toList()) {
            Booking booking = bookingRepository.lockById(bookingId).orElseThrow();
            if (booking.getStatus() == BookingStatus.PENDING) {
                lifecycle.cancelPending(booking, "Event cancelled", now);
                cancelledReservations++;
            } else if (booking.getStatus() == BookingStatus.CONFIRMED) {
                refundService.refundForCancelledEvent(booking, actor.getId());
                refundedBookings++;
            } else {
                continue;
            }
            affectedCustomers.add(booking.getCustomer().getId());
        }

        auditService.record(AuditActions.EVENT_CANCELLED, "Event", eventId, "reason", reason,
                "cancelledReservations", cancelledReservations, "refundedBookings", refundedBookings);
        for (UUID customerId : affectedCustomers) {
            notifications.publish(customerId, NotificationType.EVENT_CANCELLED, "Event cancelled",
                    event.getTitle() + " has been cancelled. Any payment you made is being refunded in full.", eventId);
        }
        cacheService.evictAfterCommit(eventId);
        return EventMapper.toDetails(eventRepository.findDetailedById(eventId).orElseThrow());
    }
}
