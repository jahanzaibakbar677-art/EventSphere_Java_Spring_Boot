package com.eventsphere.integration;

import com.eventsphere.entity.Event;
import com.eventsphere.entity.TicketCategory;
import com.eventsphere.support.AbstractIntegrationTest;
import org.junit.jupiter.api.Test;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class ReportIT extends AbstractIntegrationTest {

    @Test
    void eventAndOrganizerReportsAggregateSalesAttendanceAndRevenue() throws Exception {
        OrganizerActor organizer = verifiedOrganizer();
        Event event = publishedEvent(organizer, 100);
        TicketCategory vip = ticketCategory(event, "100.00", 10, 4);
        TicketCategory ga = ticketCategory(event, "20.00", 50, 4);
        Actor a = customer();
        Actor b = customer();
        String bookingA = confirmedBooking(a, event.getId(), vip.getId(), 2).get("id").asText();
        confirmedBooking(b, event.getId(), ga.getId(), 3);
        book(customer(), event.getId(), ga.getId(), 1); // pending, not revenue
        String ticket = ticketsOf(a, bookingA).get(0).get("id").asText();
        perform(post("/api/v1/tickets/" + ticket + "/check-in"), organizer.actor(), null).andExpect(status().isOk());

        perform(get("/api/v1/reports/event/" + event.getId()), organizer.actor(), null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.bookings.total").value(3))
                .andExpect(jsonPath("$.bookings.confirmed").value(2))
                .andExpect(jsonPath("$.bookings.pending").value(1))
                .andExpect(jsonPath("$.ticketsSold").value(5))
                .andExpect(jsonPath("$.attendance").value(1))
                .andExpect(jsonPath("$.ticketsRemaining").value(54))
                .andExpect(jsonPath("$.grossRevenue").value(260.0))
                .andExpect(jsonPath("$.categories.length()").value(2));

        perform(get("/api/v1/reports/organizer"), organizer.actor(), null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalEvents").value(1))
                .andExpect(jsonPath("$.ticketsSold").value(5))
                .andExpect(jsonPath("$.netRevenue").value(260.0));
    }

    @Test
    void organizersCannotReadOtherOrganizersReports() throws Exception {
        OrganizerActor owner = verifiedOrganizer();
        OrganizerActor other = verifiedOrganizer();
        Event event = publishedEvent(owner, 100);
        perform(get("/api/v1/reports/event/" + event.getId()), other.actor(), null).andExpect(status().isForbidden());
        perform(get("/api/v1/reports/organizer").param("organizerId", owner.organizer().getId().toString()), other.actor(), null)
                .andExpect(status().isForbidden());
        perform(get("/api/v1/reports/organizer").param("organizerId", owner.organizer().getId().toString()), admin(), null)
                .andExpect(status().isOk());
    }
}
