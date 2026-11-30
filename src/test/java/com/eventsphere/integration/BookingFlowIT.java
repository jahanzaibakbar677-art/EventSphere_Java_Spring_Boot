package com.eventsphere.integration;

import com.eventsphere.entity.Event;
import com.eventsphere.entity.TicketCategory;
import com.eventsphere.entity.enums.BookingStatus;
import com.eventsphere.service.BookingExpirationService;
import com.eventsphere.support.AbstractIntegrationTest;
import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class BookingFlowIT extends AbstractIntegrationTest {

    @Autowired
    private BookingExpirationService expirationService;

    private Map<String, Object> request(Event event, TicketCategory category, int quantity) {
        return Map.of("eventId", event.getId().toString(),
                "items", List.of(Map.of("ticketCategoryId", category.getId().toString(), "quantity", quantity)));
    }

    @Test
    void reservationCreatesPendingBookingAndDecrementsInventory() throws Exception {
        OrganizerActor organizer = verifiedOrganizer();
        Event event = publishedEvent(organizer, 100);
        TicketCategory category = ticketCategory(event, "12.50", 10, 4);

        JsonNode booking = book(customer(), event.getId(), category.getId(), 3);
        assertEquals("PENDING", booking.get("status").asText());
        assertEquals(37.5, booking.get("totalAmount").asDouble());
        assertTrue(Instant.parse(booking.get("expiresAt").asText()).isAfter(Instant.now()));
        assertEquals(7, remaining(category.getId()));
    }

    @Test
    void perCustomerLimitCountsExistingBookings() throws Exception {
        OrganizerActor organizer = verifiedOrganizer();
        Event event = publishedEvent(organizer, 100);
        TicketCategory category = ticketCategory(event, "20.00", 50, 3);
        Actor buyer = customer();

        book(buyer, event.getId(), category.getId(), 2);
        perform(post("/api/v1/bookings"), buyer, request(event, category, 2))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("PURCHASE_LIMIT_EXCEEDED"));
        assertEquals(48, remaining(category.getId()));
        book(customer(), event.getId(), category.getId(), 3); // a different customer is unaffected
    }

    @Test
    void cannotReserveMoreThanRemainingAndFailureLeavesInventoryUntouched() throws Exception {
        OrganizerActor organizer = verifiedOrganizer();
        Event event = publishedEvent(organizer, 100);
        TicketCategory scarce = ticketCategory(event, "99.00", 2, 5);
        TicketCategory plenty = ticketCategory(event, "10.00", 50, 5);

        Map<String, Object> mixed = Map.of("eventId", event.getId().toString(), "items", List.of(
                Map.of("ticketCategoryId", plenty.getId().toString(), "quantity", 2),
                Map.of("ticketCategoryId", scarce.getId().toString(), "quantity", 3)));
        perform(post("/api/v1/bookings"), customer(), mixed)
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("INSUFFICIENT_INVENTORY"));

        // the whole transaction rolled back, including the line that could have been reserved
        assertEquals(2, remaining(scarce.getId()));
        assertEquals(50, remaining(plenty.getId()));
    }

    @Test
    void invalidBookingRequestsAreRejected() throws Exception {
        OrganizerActor organizer = verifiedOrganizer();
        Event event = publishedEvent(organizer, 100);
        TicketCategory category = ticketCategory(event, "10.00", 10, 2);
        Actor buyer = customer();

        perform(post("/api/v1/bookings"), buyer, Map.of("eventId", event.getId().toString(), "items", List.of()))
                .andExpect(status().isBadRequest());
        perform(post("/api/v1/bookings"), buyer, request(event, category, 0)).andExpect(status().isBadRequest());
        perform(post("/api/v1/bookings"), buyer, Map.of("eventId", UUID.randomUUID().toString(),
                "items", List.of(Map.of("ticketCategoryId", category.getId().toString(), "quantity", 1))))
                .andExpect(status().isNotFound());

        Event other = publishedEvent(organizer, 100);
        perform(post("/api/v1/bookings"), buyer, request(other, category, 1))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_TICKET_CATEGORY"));
    }

    @Test
    void salesOutsideTheSalesWindowAreRejected() throws Exception {
        OrganizerActor organizer = verifiedOrganizer();
        Event event = publishedEvent(organizer, 100);
        TicketCategory category = ticketCategory(event, "10.00", 10, 2);
        jdbc.update("UPDATE ticket_categories SET sales_starts_at = now() + interval '1 day' WHERE id = ?", category.getId());

        perform(post("/api/v1/bookings"), customer(), request(event, category, 1))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("SALES_CLOSED"));
    }

    @Test
    void cancellingAReservationReleasesInventoryOnce() throws Exception {
        OrganizerActor organizer = verifiedOrganizer();
        Event event = publishedEvent(organizer, 100);
        TicketCategory category = ticketCategory(event, "10.00", 10, 4);
        Actor buyer = customer();
        String bookingId = book(buyer, event.getId(), category.getId(), 4).get("id").asText();
        assertEquals(6, remaining(category.getId()));

        perform(post("/api/v1/bookings/" + bookingId + "/cancel"), customer(), Map.of("reason", "not mine"))
                .andExpect(status().isNotFound());
        perform(post("/api/v1/bookings/" + bookingId + "/cancel"), buyer, Map.of("reason", "changed plans"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"));
        assertEquals(10, remaining(category.getId()));

        perform(post("/api/v1/bookings/" + bookingId + "/cancel"), buyer, null)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("BOOKING_NOT_CANCELLABLE"));
        assertEquals(10, remaining(category.getId()));
    }

    @Test
    void expiredReservationsReleaseInventoryAndCannotBePaid() throws Exception {
        OrganizerActor organizer = verifiedOrganizer();
        Event event = publishedEvent(organizer, 100);
        TicketCategory category = ticketCategory(event, "10.00", 10, 4);
        Actor buyer = customer();
        UUID bookingId = UUID.fromString(book(buyer, event.getId(), category.getId(), 3).get("id").asText());
        assertEquals(7, remaining(category.getId()));

        assertFalse(expirationService.expireIfDue(bookingId), "not yet due");
        jdbc.update("UPDATE bookings SET expires_at = ? WHERE id = ?", Timestamp.from(Instant.now().minusSeconds(5)), bookingId);
        assertTrue(expirationService.findExpiredIds(500).contains(bookingId));
        assertTrue(expirationService.expireIfDue(bookingId));
        assertFalse(expirationService.expireIfDue(bookingId), "expiry is idempotent");

        assertEquals(10, remaining(category.getId()));
        perform(get("/api/v1/bookings/" + bookingId), buyer, null)
                .andExpect(jsonPath("$.status").value(BookingStatus.EXPIRED.name()));
        perform(post("/api/v1/payments").header("Idempotency-Key", "expired-" + UUID.randomUUID()), buyer,
                Map.of("bookingId", bookingId.toString()))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("BOOKING_NOT_PAYABLE"));
    }

    @Test
    void customersOnlySeeTheirOwnBookingsWhileOrganizersSeeTheirEventsBookings() throws Exception {
        OrganizerActor organizer = verifiedOrganizer();
        Event event = publishedEvent(organizer, 100);
        TicketCategory category = ticketCategory(event, "10.00", 10, 4);
        Actor alice = customer();
        Actor bob = customer();
        book(alice, event.getId(), category.getId(), 1);
        book(bob, event.getId(), category.getId(), 1);

        perform(get("/api/v1/bookings"), alice, null).andExpect(jsonPath("$.totalElements").value(1));
        perform(get("/api/v1/bookings").param("eventId", event.getId().toString()), alice, null)
                .andExpect(jsonPath("$.totalElements").value(1));
        perform(get("/api/v1/bookings").param("eventId", event.getId().toString()), organizer.actor(), null)
                .andExpect(jsonPath("$.totalElements").value(2));
        perform(get("/api/v1/bookings").param("eventId", event.getId().toString()), verifiedOrganizer().actor(), null)
                .andExpect(jsonPath("$.totalElements").value(0));
    }
}
