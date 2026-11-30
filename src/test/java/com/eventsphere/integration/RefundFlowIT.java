package com.eventsphere.integration;

import com.eventsphere.entity.Event;
import com.eventsphere.entity.TicketCategory;
import com.eventsphere.support.AbstractIntegrationTest;
import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class RefundFlowIT extends AbstractIntegrationTest {

    private String statusOf(String table, String id) {
        return jdbc.queryForObject("SELECT status FROM " + table + " WHERE id = ?::uuid", String.class, id);
    }

    private long tickets(String bookingId, String status) {
        return count("SELECT count(*) FROM tickets WHERE booking_id = ?::uuid AND status = ?", bookingId, status);
    }

    @Test
    void approvedRefundIsProcessedOnceAndInvalidatesTickets() throws Exception {
        OrganizerActor organizer = verifiedOrganizer();
        Event event = publishedEvent(organizer, 100);
        TicketCategory category = ticketCategory(event, "60.00", 10, 4);
        Actor buyer = customer();
        JsonNode booking = confirmedBooking(buyer, event.getId(), category.getId(), 2);
        String bookingId = booking.get("id").asText();
        String token = ticketsOf(buyer, bookingId).get(0).get("verificationToken").asText();
        assertEquals(8, remaining(category.getId()));

        String refundId = read(perform(post("/api/v1/refunds"), buyer, Map.of("bookingId", bookingId, "reason", "Ill"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("REQUESTED"))
                .andExpect(jsonPath("$.amount").value(120.0)).andReturn()).get("id").asText();
        perform(post("/api/v1/refunds"), buyer, Map.of("bookingId", bookingId, "reason", "again"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("REFUND_ALREADY_EXISTS"));

        perform(post("/api/v1/refunds/" + refundId + "/process"), organizer.actor(), null)
                .andExpect(status().isConflict()); // must be approved first
        perform(post("/api/v1/refunds/" + refundId + "/approve"), verifiedOrganizer().actor(), null)
                .andExpect(status().isForbidden());
        perform(post("/api/v1/refunds/" + refundId + "/approve"), buyer, null).andExpect(status().isForbidden());
        perform(post("/api/v1/refunds/" + refundId + "/approve"), organizer.actor(), Map.of("note", "OK"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("APPROVED"));
        perform(post("/api/v1/refunds/" + refundId + "/process"), organizer.actor(), null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PROCESSED"));
        perform(post("/api/v1/refunds/" + refundId + "/process"), admin(), null)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("REFUND_ALREADY_PROCESSED"));

        assertEquals("REFUNDED", statusOf("bookings", bookingId));
        assertEquals(0, tickets(bookingId, "VALID"));
        assertEquals(2, tickets(bookingId, "REFUNDED"));
        assertEquals(10, remaining(category.getId()), "refunded seats return to sale");
        assertEquals(1L, count("SELECT count(*) FROM payments WHERE booking_id = ?::uuid AND status = 'REFUNDED'", bookingId));

        perform(post("/api/v1/tickets/verify"), organizer.actor(), Map.of("token", token))
                .andExpect(jsonPath("$.result").value("REFUNDED"))
                .andExpect(jsonPath("$.admissible").value(false));
    }

    @Test
    void rejectedRefundLeavesBookingIntactAndCanBeRequestedAgain() throws Exception {
        OrganizerActor organizer = verifiedOrganizer();
        Event event = publishedEvent(organizer, 100);
        TicketCategory category = ticketCategory(event, "10.00", 10, 4);
        Actor buyer = customer();
        String bookingId = confirmedBooking(buyer, event.getId(), category.getId(), 1).get("id").asText();

        String refundId = read(perform(post("/api/v1/refunds"), buyer, Map.of("bookingId", bookingId, "reason", "x"))
                .andReturn()).get("id").asText();
        perform(post("/api/v1/refunds/" + refundId + "/reject"), admin(), Map.of("note", "Outside policy"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("REJECTED"));
        assertEquals("CONFIRMED", statusOf("bookings", bookingId));
        assertEquals(1, tickets(bookingId, "VALID"));

        perform(post("/api/v1/refunds"), buyer, Map.of("bookingId", bookingId, "reason", "second try"))
                .andExpect(status().isCreated());
    }

    @Test
    void usedTicketsAndUnpaidBookingsCannotBeRefunded() throws Exception {
        OrganizerActor organizer = verifiedOrganizer();
        Event event = publishedEvent(organizer, 100);
        TicketCategory category = ticketCategory(event, "10.00", 10, 4);
        Actor buyer = customer();
        String bookingId = confirmedBooking(buyer, event.getId(), category.getId(), 1).get("id").asText();
        String ticketId = ticketsOf(buyer, bookingId).get(0).get("id").asText();
        perform(post("/api/v1/tickets/" + ticketId + "/check-in"), organizer.actor(), null).andExpect(status().isOk());

        perform(post("/api/v1/refunds"), buyer, Map.of("bookingId", bookingId, "reason", "after entry"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("TICKET_ALREADY_USED"));

        String pending = book(buyer, event.getId(), category.getId(), 1).get("id").asText();
        perform(post("/api/v1/refunds"), buyer, Map.of("bookingId", pending, "reason", "unpaid"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("BOOKING_NOT_REFUNDABLE"));
    }

    @Test
    void cancellingAnEventRefundsPaidBookingsAndReleasesReservations() throws Exception {
        OrganizerActor organizer = verifiedOrganizer();
        Event event = publishedEvent(organizer, 100);
        TicketCategory category = ticketCategory(event, "30.00", 10, 4);
        Actor paid = customer();
        Actor unpaid = customer();
        Actor requested = customer();
        String paidBooking = confirmedBooking(paid, event.getId(), category.getId(), 2).get("id").asText();
        String requestedBooking = confirmedBooking(requested, event.getId(), category.getId(), 1).get("id").asText();
        perform(post("/api/v1/refunds"), requested, Map.of("bookingId", requestedBooking, "reason", "early")).andExpect(status().isCreated());
        String unpaidBooking = book(unpaid, event.getId(), category.getId(), 3).get("id").asText();
        assertEquals(4, remaining(category.getId()));

        perform(post("/api/v1/events/" + event.getId() + "/cancel"), organizer.actor(), Map.of("reason", "Venue flooded"))
                .andExpect(status().isOk());

        assertEquals("REFUNDED", statusOf("bookings", paidBooking));
        assertEquals("REFUNDED", statusOf("bookings", requestedBooking));
        assertEquals("CANCELLED", statusOf("bookings", unpaidBooking));
        assertEquals(0, tickets(paidBooking, "VALID"));
        assertEquals(2, tickets(paidBooking, "REFUNDED"));
        assertEquals(1L, count("SELECT count(*) FROM refunds WHERE booking_id = ?::uuid", requestedBooking),
                "the customer's pending request is reused, not duplicated");
        assertEquals(2L, count("""
                SELECT count(*) FROM refunds r JOIN bookings b ON b.id = r.booking_id
                WHERE b.event_id = ? AND r.status = 'PROCESSED'""", event.getId()));
        perform(get("/api/v1/refunds"), paid, null).andExpect(jsonPath("$.content[0].status").value("PROCESSED"));
    }
}
