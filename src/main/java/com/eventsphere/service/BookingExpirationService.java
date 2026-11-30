package com.eventsphere.service;

import com.eventsphere.entity.Booking;
import com.eventsphere.entity.enums.NotificationType;
import com.eventsphere.notification.NotificationPublisher;
import com.eventsphere.repository.BookingRepository;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Service
public class BookingExpirationService {

    private final BookingRepository bookingRepository;
    private final BookingLifecycle lifecycle;
    private final AuditService auditService;
    private final NotificationPublisher notifications;
    private final Clock clock;

    public BookingExpirationService(BookingRepository bookingRepository, BookingLifecycle lifecycle,
                                    AuditService auditService, NotificationPublisher notifications, Clock clock) {
        this.bookingRepository = bookingRepository;
        this.lifecycle = lifecycle;
        this.auditService = auditService;
        this.notifications = notifications;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public List<UUID> findExpiredIds(int batchSize) {
        return bookingRepository.findExpiredPendingIds(clock.instant(), PageRequest.of(0, batchSize));
    }

    /**
     * Expires one booking in its own transaction. The row lock plus the status re-check make this safe
     * against a concurrent payment confirmation and against several application instances running the job.
     *
     * @return true if the booking was expired by this call
     */
    @Transactional
    public boolean expireIfDue(UUID bookingId) {
        Instant now = clock.instant();
        Booking booking = bookingRepository.lockById(bookingId).orElse(null);
        if (booking == null || !booking.isReservationExpired(now)) {
            return false;
        }
        lifecycle.expirePending(booking, now);
        auditService.recordAs(null, "system", AuditActions.BOOKING_EXPIRED, "Booking", bookingId,
                "reference", booking.getReference());
        notifications.publish(booking.getCustomer().getId(), NotificationType.BOOKING_EXPIRED, "Reservation expired",
                "Booking " + booking.getReference() + " expired before payment and its tickets were released.", bookingId);
        return true;
    }
}
