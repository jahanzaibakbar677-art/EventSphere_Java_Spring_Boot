package com.eventsphere.integration;

import com.eventsphere.entity.Event;
import com.eventsphere.entity.TicketCategory;
import com.eventsphere.support.AbstractIntegrationTest;
import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class TicketVerificationIT extends AbstractIntegrationTest {

    @Test
    void ticketsAreVerifiedCheckedInOnceAndProtectedFromOtherOrganizers() throws Exception {
        OrganizerActor organizer = verifiedOrganizer();
        Event event = publishedEvent(organizer, 100);
        TicketCategory category = ticketCategory(event, "40.00", 10, 4);
        Actor buyer = customer();
        JsonNode booking = confirmedBooking(buyer, event.getId(), category.getId(), 2);
        List<JsonNode> tickets = ticketsOf(buyer, booking.get("id").asText());
        assertEquals(2, tickets.size());
        JsonNode ticket = tickets.get(0);
        String token = ticket.get("verificationToken").asText();
        String ticketId = ticket.get("id").asText();

        perform(post("/api/v1/tickets/verify"), organizer.actor(), Map.of("token", token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result").value("VALID"))
                .andExpect(jsonPath("$.admissible").value(true));

        // tampered and foreign tokens never reveal anything
        perform(post("/api/v1/tickets/verify"), organizer.actor(), Map.of("token", token.substring(0, token.length() - 2) + "AA"))
                .andExpect(jsonPath("$.result").value("INVALID"));
        perform(post("/api/v1/tickets/verify"), verifiedOrganizer().actor(), Map.of("token", token))
                .andExpect(jsonPath("$.result").value("INVALID"))
                .andExpect(jsonPath("$.ticketId").doesNotExist());

        perform(post("/api/v1/tickets/" + ticketId + "/check-in"), organizer.actor(), null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("USED"));
        perform(post("/api/v1/tickets/" + ticketId + "/check-in"), organizer.actor(), null)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("TICKET_ALREADY_USED"));
        perform(post("/api/v1/tickets/verify"), organizer.actor(), Map.of("token", token))
                .andExpect(jsonPath("$.result").value("ALREADY_USED"))
                .andExpect(jsonPath("$.admissible").value(false));

        perform(post("/api/v1/tickets/" + ticketId + "/check-in"), verifiedOrganizer().actor(), null)
                .andExpect(status().isForbidden());
        perform(post("/api/v1/tickets/" + ticketId + "/check-in"), buyer, null)
                .andExpect(status().isForbidden());

        perform(get("/api/v1/events/" + event.getId() + "/attendees"), organizer.actor(), null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(2))
                .andExpect(jsonPath("$.content[0].verificationToken").doesNotExist());
    }

    @Test
    void ownersCanDownloadAQrCodeButOthersCannot() throws Exception {
        OrganizerActor organizer = verifiedOrganizer();
        Event event = publishedEvent(organizer, 100);
        TicketCategory category = ticketCategory(event, "5.00", 10, 4);
        Actor buyer = customer();
        JsonNode booking = confirmedBooking(buyer, event.getId(), category.getId(), 1);
        String ticketId = ticketsOf(buyer, booking.get("id").asText()).get(0).get("id").asText();

        byte[] png = perform(get("/api/v1/tickets/" + ticketId + "/qr"), buyer, null)
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsByteArray();
        byte[] signature = {(byte) 0x89, 'P', 'N', 'G'};
        assertArrayEquals(signature, java.util.Arrays.copyOf(png, 4));

        perform(get("/api/v1/tickets/" + ticketId + "/qr"), customer(), null).andExpect(status().isNotFound());
        perform(get("/api/v1/tickets/" + ticketId), customer(), null).andExpect(status().isNotFound());
    }
}
