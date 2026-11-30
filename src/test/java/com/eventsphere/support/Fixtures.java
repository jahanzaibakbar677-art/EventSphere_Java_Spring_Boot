package com.eventsphere.support;

import com.eventsphere.entity.Booking;
import com.eventsphere.entity.Event;
import com.eventsphere.entity.EventCategory;
import com.eventsphere.entity.Organizer;
import com.eventsphere.entity.Payment;
import com.eventsphere.entity.TicketCategory;
import com.eventsphere.entity.User;
import com.eventsphere.entity.Venue;
import com.eventsphere.entity.enums.PublicationStatus;
import com.eventsphere.entity.enums.RoleName;
import com.eventsphere.security.AppUserPrincipal;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.Set;
import java.util.UUID;

import static com.eventsphere.support.TestEntities.withId;

/** In-memory entity graphs with ids, for Mockito-based unit tests. */
public final class Fixtures {

    private Fixtures() {
    }

    public static User user(String email) {
        return withId(new User(email, "hash", "Test " + email, null), UUID.randomUUID());
    }

    public static AppUserPrincipal principal(User user, RoleName... roles) {
        return new AppUserPrincipal(user.getId(), user.getEmail(), user.getFullName(), "hash", Set.of(roles), true);
    }

    public static Event publishedEvent(Instant now) {
        User owner = user("org-" + UUID.randomUUID() + "@test.dev");
        Organizer organizer = withId(new Organizer(owner, "Org", owner.getEmail()), UUID.randomUUID());
        Event event = withId(new Event(organizer, withId(new EventCategory("CONCERT", "Concerts", null), UUID.randomUUID()),
                withId(new Venue("Hall", "Road 1", "City", "Country", 1000), UUID.randomUUID()), "Test Event"), UUID.randomUUID());
        event.setStartsAt(now.plus(Duration.ofDays(10)));
        event.setEndsAt(now.plus(Duration.ofDays(10)).plus(Duration.ofHours(3)));
        event.setBookingOpensAt(now.minus(Duration.ofDays(1)));
        event.setBookingClosesAt(now.plus(Duration.ofDays(9)));
        event.setCapacity(500);
        event.setPublicationStatus(PublicationStatus.PUBLISHED);
        return event;
    }

    public static TicketCategory category(Event event, String name, String price, int total, int maxPerCustomer, Instant now) {
        return withId(new TicketCategory(event, name, new BigDecimal(price), total, maxPerCustomer,
                now.minus(Duration.ofDays(1)), event.getBookingClosesAt()), UUID.randomUUID());
    }

    public static Booking pendingBooking(User customer, Event event, TicketCategory category, int qty, Instant expiresAt) {
        Booking booking = withId(new Booking("BK-TEST" + UUID.randomUUID().toString().substring(0, 4), customer, event,
                "USD", expiresAt), UUID.randomUUID());
        booking.addItem(category, qty);
        return booking;
    }

    public static Payment pendingPayment(Booking booking, String idempotencyKey) {
        return withId(new Payment(booking, "PAY-TEST", idempotencyKey, booking.getTotalAmount(), "USD"), UUID.randomUUID());
    }
}
