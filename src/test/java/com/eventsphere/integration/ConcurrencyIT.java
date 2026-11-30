package com.eventsphere.integration;

import com.eventsphere.dto.booking.CreateBookingRequest;
import com.eventsphere.entity.Event;
import com.eventsphere.entity.TicketCategory;
import com.eventsphere.entity.enums.RoleName;
import com.eventsphere.exception.ApiException;
import com.eventsphere.security.AppUserPrincipal;
import com.eventsphere.service.BookingService;
import com.eventsphere.service.PaymentService;
import com.eventsphere.support.AbstractIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Runs real concurrent transactions against PostgreSQL. These tests prove the oversell protection
 * (atomic conditional UPDATE) and idempotent payment confirmation (row locks) under contention.
 */
class ConcurrencyIT extends AbstractIntegrationTest {

    @Autowired
    private BookingService bookingService;
    @Autowired
    private PaymentService paymentService;

    private <T> List<Future<T>> runConcurrently(List<Callable<T>> tasks) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(tasks.size());
        CountDownLatch start = new CountDownLatch(1);
        try {
            List<Future<T>> futures = new ArrayList<>();
            for (Callable<T> task : tasks) {
                futures.add(pool.submit(() -> {
                    start.await();
                    return task.call();
                }));
            }
            start.countDown(); // release all threads at once
            pool.shutdown();
            pool.awaitTermination(60, TimeUnit.SECONDS);
            return futures;
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void tenCustomersRacingForFiveTicketsNeverOversell() throws Exception {
        OrganizerActor organizer = verifiedOrganizer();
        Event event = publishedEvent(organizer, 100);
        TicketCategory category = ticketCategory(event, "75.00", 5, 1);

        AtomicInteger succeeded = new AtomicInteger();
        AtomicInteger soldOut = new AtomicInteger();
        List<Callable<Void>> tasks = new ArrayList<>();
        for (int i = 0; i < 10; i++) {
            Actor customer = customer();
            AppUserPrincipal principal = AppUserPrincipal.from(customer.user());
            tasks.add(() -> {
                try {
                    bookingService.create(principal, new CreateBookingRequest(event.getId(),
                            List.of(new CreateBookingRequest.Item(category.getId(), 1))));
                    succeeded.incrementAndGet();
                } catch (ApiException e) {
                    if ("INSUFFICIENT_INVENTORY".equals(e.getCode())) {
                        soldOut.incrementAndGet();
                    } else {
                        throw e;
                    }
                }
                return null;
            });
        }
        for (Future<Void> f : runConcurrently(tasks)) {
            f.get();
        }

        assertEquals(5, succeeded.get());
        assertEquals(5, soldOut.get());
        assertEquals(0, remaining(category.getId()));
        assertEquals(5L, count("""
                SELECT coalesce(sum(bi.quantity), 0) FROM booking_items bi JOIN bookings b ON b.id = bi.booking_id
                WHERE bi.ticket_category_id = ? AND b.status = 'PENDING'""", category.getId()));
    }

    @Test
    void oneCustomerFiringParallelRequestsCannotExceedThePerCustomerLimit() throws Exception {
        OrganizerActor organizer = verifiedOrganizer();
        Event event = publishedEvent(organizer, 100);
        TicketCategory category = ticketCategory(event, "10.00", 50, 2);
        Actor customer = customer();
        AppUserPrincipal principal = AppUserPrincipal.from(customer.user());

        List<Callable<Boolean>> tasks = new ArrayList<>();
        for (int i = 0; i < 6; i++) {
            tasks.add(() -> {
                try {
                    bookingService.create(principal, new CreateBookingRequest(event.getId(),
                            List.of(new CreateBookingRequest.Item(category.getId(), 1))));
                    return true;
                } catch (ApiException e) {
                    return false;
                }
            });
        }
        long ok = 0;
        for (Future<Boolean> f : runConcurrently(tasks)) {
            if (f.get()) {
                ok++;
            }
        }
        assertEquals(2, ok);
        assertEquals(48, remaining(category.getId()));
    }

    @Test
    void parallelPaymentConfirmationsIssueTicketsExactlyOnce() throws Exception {
        OrganizerActor organizer = verifiedOrganizer();
        Event event = publishedEvent(organizer, 100);
        TicketCategory category = ticketCategory(event, "20.00", 10, 4);
        Actor customer = customer();
        AppUserPrincipal principal = new AppUserPrincipal(customer.id(), customer.user().getEmail(), "C", "x",
                java.util.Set.of(RoleName.CUSTOMER), true);
        UUID bookingId = UUID.fromString(book(customer, event.getId(), category.getId(), 3).get("id").asText());
        UUID paymentId = UUID.fromString(initiatePayment(customer, bookingId).get("id").asText());

        List<Callable<String>> tasks = new ArrayList<>();
        for (int i = 0; i < 8; i++) {
            tasks.add(() -> paymentService.simulateSuccess(paymentId, principal).status().name());
        }
        for (Future<String> f : runConcurrently(tasks)) {
            assertEquals("SUCCESS", f.get());
        }
        assertEquals(3L, count("SELECT count(*) FROM tickets WHERE booking_id = ?", bookingId));
        assertEquals("CONFIRMED", jdbc.queryForObject("SELECT status FROM bookings WHERE id = ?", String.class, bookingId));
    }
}
