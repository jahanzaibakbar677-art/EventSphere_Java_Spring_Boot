package com.eventsphere.integration;

import com.eventsphere.entity.Event;
import com.eventsphere.entity.TicketCategory;
import com.eventsphere.support.AbstractIntegrationTest;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class TicketCategoryIT extends AbstractIntegrationTest {

    private Map<String, Object> body(Event event, String name, Object price, int total, int max) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("name", name);
        body.put("price", price);
        body.put("totalQuantity", total);
        body.put("maxPerCustomer", max);
        body.put("salesStartsAt", event.getBookingOpensAt().toString());
        body.put("salesEndsAt", event.getBookingClosesAt().toString());
        return body;
    }

    @Test
    void createsCategoriesAndValidatesPriceCapacityAndUniqueness() throws Exception {
        OrganizerActor organizer = verifiedOrganizer();
        Event event = publishedEvent(organizer, 100);
        String url = "/api/v1/events/" + event.getId() + "/ticket-categories";

        perform(post(url), organizer.actor(), body(event, "VIP", "149.99", 20, 2))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.price").value(149.99))
                .andExpect(jsonPath("$.remainingQuantity").value(20))
                .andExpect(jsonPath("$.onSale").value(true));

        perform(post(url), organizer.actor(), body(event, "Negative", "-1.00", 5, 1))
                .andExpect(status().isBadRequest());
        perform(post(url), organizer.actor(), body(event, "Fractions", "10.999", 5, 1))
                .andExpect(status().isBadRequest());
        perform(post(url), organizer.actor(), body(event, "vip", "10.00", 5, 1))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("DUPLICATE_TICKET_CATEGORY"));
        perform(post(url), organizer.actor(), body(event, "Overflow", "10.00", 81, 1))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("CAPACITY_EXCEEDED"));

        Map<String, Object> lateSales = body(event, "Late", "10.00", 5, 1);
        lateSales.put("salesEndsAt", event.getEndsAt().toString());
        perform(post(url), organizer.actor(), lateSales).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_SALES_WINDOW"));

        perform(post(url), verifiedOrganizer().actor(), body(event, "Intruder", "1.00", 1, 1))
                .andExpect(status().isForbidden());
    }

    @Test
    void totalQuantityCannotDropBelowTicketsAlreadyReserved() throws Exception {
        OrganizerActor organizer = verifiedOrganizer();
        Event event = publishedEvent(organizer, 100);
        TicketCategory category = ticketCategory(event, "30.00", 10, 5);
        book(customer(), event.getId(), category.getId(), 4);

        perform(put("/api/v1/ticket-categories/" + category.getId()), organizer.actor(), body(event, category.getName(), "30.00", 3, 5))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("QUANTITY_BELOW_SOLD"));
        assertEquals(6, remaining(category.getId()));

        perform(put("/api/v1/ticket-categories/" + category.getId()), organizer.actor(), body(event, category.getName(), "35.00", 20, 5))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalQuantity").value(20))
                .andExpect(jsonPath("$.remainingQuantity").value(16));
    }

    @Test
    void deactivatedCategoriesStopSelling() throws Exception {
        OrganizerActor organizer = verifiedOrganizer();
        Event event = publishedEvent(organizer, 100);
        TicketCategory category = ticketCategory(event, "15.00", 10, 2);

        perform(delete("/api/v1/ticket-categories/" + category.getId()), organizer.actor(), null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.active").value(false));
        perform(post("/api/v1/bookings"), customer(), Map.of("eventId", event.getId().toString(),
                "items", java.util.List.of(Map.of("ticketCategoryId", category.getId().toString(), "quantity", 1))))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("SALES_CLOSED"));
    }
}
