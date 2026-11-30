package com.eventsphere.unit;

import com.eventsphere.entity.Booking;
import com.eventsphere.entity.Event;
import com.eventsphere.entity.EventCategory;
import com.eventsphere.entity.Organizer;
import com.eventsphere.entity.TicketCategory;
import com.eventsphere.entity.User;
import com.eventsphere.entity.Venue;
import com.eventsphere.entity.enums.BookingStatus;
import com.eventsphere.entity.enums.EventStatus;
import com.eventsphere.entity.enums.PublicationStatus;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Pure domain rules on entities (no Spring, no database). */
class DomainModelTest {

    private final Instant now = Instant.parse("2026-06-01T12:00:00Z");

    private Event event() {
        User user = new User("o@test.dev", "x", "Org", null);
        Event event = new Event(new Organizer(user, "Org Co", "o@test.dev"), new EventCategory("CONCERT", "Concerts", null),
                new Venue("Hall", "1 Road", "City", "Country", 100), "Show");
        event.setStartsAt(now.plus(Duration.ofDays(5)));
        event.setEndsAt(now.plus(Duration.ofDays(5)).plus(Duration.ofHours(3)));
        event.setBookingOpensAt(now.minus(Duration.ofDays(1)));
        event.setBookingClosesAt(now.plus(Duration.ofDays(5)));
        event.setCapacity(100);
        event.setPublicationStatus(PublicationStatus.PUBLISHED);
        return event;
    }

    @Test
    void bookingTotalsUseExactDecimalArithmetic() {
        Event event = event();
        TicketCategory a = new TicketCategory(event, "A", new BigDecimal("19.99"), 10, 5, now, now.plus(Duration.ofDays(1)));
        TicketCategory b = new TicketCategory(event, "B", new BigDecimal("0.10"), 10, 5, now, now.plus(Duration.ofDays(1)));
        Booking booking = new Booking("BK-1", new User("c@test.dev", "x", "C", null), event, "USD", now.plusSeconds(900));
        booking.addItem(a, 3);
        booking.addItem(b, 3);
        assertEquals(new BigDecimal("60.27"), booking.getTotalAmount());
        assertEquals(6, booking.totalTickets());
        assertEquals(BookingStatus.PENDING, booking.getStatus());
    }

    @Test
    void reservationExpiresOnlyWhilePending() {
        Booking booking = new Booking("BK-2", new User("c@test.dev", "x", "C", null), event(), "USD", now);
        assertTrue(booking.isReservationExpired(now));
        assertFalse(booking.isReservationExpired(now.minusSeconds(1)));
        booking.confirm(now);
        assertFalse(booking.isReservationExpired(now.plusSeconds(3600)));
    }

    @Test
    void eventIsBookableOnlyWhenPublishedScheduledAndWithinWindow() {
        Event event = event();
        assertTrue(event.isBookable(now));
        assertFalse(event.isBookable(event.getBookingClosesAt()));
        assertFalse(event.isBookable(event.getBookingOpensAt().minusSeconds(1)));
        event.setPublicationStatus(PublicationStatus.UNPUBLISHED);
        assertFalse(event.isBookable(now));
        event.setPublicationStatus(PublicationStatus.PUBLISHED);
        event.setStatus(EventStatus.CANCELLED);
        assertFalse(event.isBookable(now));
    }

    @Test
    void ticketCategorySalesWindowIsHalfOpenAndRespectsActiveFlag() {
        TicketCategory tc = new TicketCategory(event(), "GA", BigDecimal.TEN, 10, 2, now, now.plusSeconds(60));
        assertTrue(tc.isOnSale(now));
        assertFalse(tc.isOnSale(now.plusSeconds(60)));
        assertFalse(tc.isOnSale(now.minusSeconds(1)));
        tc.setActive(false);
        assertFalse(tc.isOnSale(now));
        assertEquals(10, tc.getRemainingQuantity());
    }
}
