package com.eventsphere.service;

import com.eventsphere.entity.Booking;
import com.eventsphere.entity.enums.PaymentStatus;
import com.eventsphere.repository.PaymentRepository;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;

/**
 * State transitions shared by cancellation, expiry, failed confirmation and event cancellation.
 * Callers must hold the booking's row lock.
 */
@Component
public class BookingLifecycle {

    private final InventoryService inventoryService;
    private final PaymentRepository paymentRepository;

    public BookingLifecycle(InventoryService inventoryService, PaymentRepository paymentRepository) {
        this.inventoryService = inventoryService;
        this.paymentRepository = paymentRepository;
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void cancelPending(Booking booking, String reason, Instant now) {
        inventoryService.release(booking);
        booking.cancel(now, reason);
        failOpenPayment(booking, "Booking cancelled", now);
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void expirePending(Booking booking, Instant now) {
        inventoryService.release(booking);
        booking.expire(now);
        failOpenPayment(booking, "Reservation expired", now);
    }

    private void failOpenPayment(Booking booking, String reason, Instant now) {
        paymentRepository.findFirstByBooking_IdAndStatus(booking.getId(), PaymentStatus.PENDING)
                .ifPresent(p -> p.markFailed(null, reason, now));
    }
}
