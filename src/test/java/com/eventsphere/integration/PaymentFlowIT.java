package com.eventsphere.integration;

import com.eventsphere.entity.Event;
import com.eventsphere.entity.TicketCategory;
import com.eventsphere.support.AbstractIntegrationTest;
import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;

import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class PaymentFlowIT extends AbstractIntegrationTest {

    private record Setup(Actor buyer, String bookingId, TicketCategory category) {
    }

    private Setup pendingBooking(int quantity) throws Exception {
        OrganizerActor organizer = verifiedOrganizer();
        Event event = publishedEvent(organizer, 100);
        TicketCategory category = ticketCategory(event, "25.00", 20, 5);
        Actor buyer = customer();
        String bookingId = book(buyer, event.getId(), category.getId(), quantity).get("id").asText();
        return new Setup(buyer, bookingId, category);
    }

    @Test
    void initiationIsIdempotentPerKeyAndRequiresTheHeader() throws Exception {
        Setup s = pendingBooking(2);
        String body = "{\"bookingId\":\"" + s.bookingId() + "\"}";

        mvc.perform(post("/api/v1/payments").header("Authorization", s.buyer().bearer())
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest());

        String key = "pay-" + UUID.randomUUID();
        JsonNode first = read(mvc.perform(post("/api/v1/payments").header("Authorization", s.buyer().bearer())
                        .header("Idempotency-Key", key).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andExpect(jsonPath("$.amount").value(50.0)).andReturn());
        JsonNode replay = read(mvc.perform(post("/api/v1/payments").header("Authorization", s.buyer().bearer())
                        .header("Idempotency-Key", key).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk()).andReturn());
        assertEquals(first.get("id").asText(), replay.get("id").asText());

        // a different key still returns the one open payment for this booking
        JsonNode other = read(mvc.perform(post("/api/v1/payments").header("Authorization", s.buyer().bearer())
                        .header("Idempotency-Key", "pay-" + UUID.randomUUID()).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk()).andReturn());
        assertEquals(first.get("id").asText(), other.get("id").asText());
        assertEquals(1, count("SELECT count(*) FROM payments WHERE booking_id = ?::uuid", s.bookingId()));
    }

    @Test
    void successfulPaymentConfirmsBookingAndIssuesOneTicketPerSeat() throws Exception {
        Setup s = pendingBooking(3);
        String paymentId = initiatePayment(s.buyer(), UUID.fromString(s.bookingId())).get("id").asText();

        perform(post("/api/v1/payments/" + paymentId + "/simulate-success"), s.buyer(), null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SUCCESS"))
                .andExpect(jsonPath("$.gatewayReference").exists());
        perform(get("/api/v1/bookings/" + s.bookingId()), s.buyer(), null)
                .andExpect(jsonPath("$.status").value("CONFIRMED"));
        assertEquals(3, count("SELECT count(*) FROM tickets WHERE booking_id = ?::uuid AND status = 'VALID'", s.bookingId()));

        // duplicate confirmation: same outcome, no extra tickets, no second captured payment
        perform(post("/api/v1/payments/" + paymentId + "/simulate-success"), s.buyer(), null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SUCCESS"));
        assertEquals(3, count("SELECT count(*) FROM tickets WHERE booking_id = ?::uuid", s.bookingId()));
        perform(post("/api/v1/payments/" + paymentId + "/simulate-failure"), s.buyer(), null)
                .andExpect(status().isConflict());

        // a paid booking cannot be paid again
        perform(post("/api/v1/payments").header("Idempotency-Key", "again-" + UUID.randomUUID()), s.buyer(),
                Map.of("bookingId", s.bookingId()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("BOOKING_ALREADY_PAID"));
        assertEquals(17, remaining(s.category().getId()), "confirmed seats stay reserved");
    }

    @Test
    void failedPaymentKeepsReservationAndAllowsRetry() throws Exception {
        Setup s = pendingBooking(1);
        String failedId = initiatePayment(s.buyer(), UUID.fromString(s.bookingId())).get("id").asText();
        perform(post("/api/v1/payments/" + failedId + "/simulate-failure"), s.buyer(), Map.of("reason", "Insufficient funds"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("FAILED"))
                .andExpect(jsonPath("$.failureReason").value("Insufficient funds"));
        perform(get("/api/v1/bookings/" + s.bookingId()), s.buyer(), null).andExpect(jsonPath("$.status").value("PENDING"));
        assertEquals(0, count("SELECT count(*) FROM tickets WHERE booking_id = ?::uuid", s.bookingId()));

        String retryId = initiatePayment(s.buyer(), UUID.fromString(s.bookingId())).get("id").asText();
        perform(post("/api/v1/payments/" + retryId + "/simulate-success"), s.buyer(), null)
                .andExpect(jsonPath("$.status").value("SUCCESS"));
        perform(post("/api/v1/payments/" + failedId + "/simulate-success"), s.buyer(), null)
                .andExpect(status().isConflict());
        assertEquals(1, count("SELECT count(*) FROM payments WHERE booking_id = ?::uuid AND status = 'SUCCESS'", s.bookingId()));
    }

    @Test
    void paymentsArePrivateToTheirCustomer() throws Exception {
        Setup s = pendingBooking(1);
        String paymentId = initiatePayment(s.buyer(), UUID.fromString(s.bookingId())).get("id").asText();
        Actor stranger = customer();
        perform(get("/api/v1/payments/" + paymentId), stranger, null).andExpect(status().isNotFound());
        perform(post("/api/v1/payments/" + paymentId + "/simulate-success"), stranger, null).andExpect(status().isNotFound());
        perform(post("/api/v1/payments").header("Idempotency-Key", "steal-" + UUID.randomUUID()), stranger,
                Map.of("bookingId", s.bookingId())).andExpect(status().isNotFound());
        perform(get("/api/v1/payments"), s.buyer(), null).andExpect(jsonPath("$.totalElements").value(1));
    }
}
