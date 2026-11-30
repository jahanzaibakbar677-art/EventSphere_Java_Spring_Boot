package com.eventsphere.integration;

import com.eventsphere.entity.Event;
import com.eventsphere.entity.Venue;
import com.eventsphere.entity.enums.PublicationStatus;
import com.eventsphere.support.AbstractIntegrationTest;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class EventManagementIT extends AbstractIntegrationTest {

    private static final String CONCERT = "00000000-0000-0000-0001-000000000001";

    private Map<String, Object> eventBody(String title, UUID venueId, int capacity, Instant start) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("title", title);
        body.put("description", "Integration test event");
        body.put("categoryId", CONCERT);
        body.put("venueId", venueId.toString());
        body.put("startsAt", start.toString());
        body.put("endsAt", start.plus(Duration.ofHours(3)).toString());
        body.put("bookingOpensAt", Instant.now().minus(Duration.ofHours(1)).truncatedTo(ChronoUnit.SECONDS).toString());
        body.put("bookingClosesAt", start.toString());
        body.put("capacity", capacity);
        body.put("currency", "USD");
        return body;
    }

    private Instant inDays(int days) {
        return Instant.now().plus(Duration.ofDays(days)).truncatedTo(ChronoUnit.SECONDS);
    }

    @Test
    void verifiedOrganizerCreatesDraftEventThatIsHiddenFromCustomers() throws Exception {
        OrganizerActor organizer = verifiedOrganizer();
        Venue venue = venue(500);
        String id = read(perform(post("/api/v1/events"), organizer.actor(), eventBody("Draft Show", venue.getId(), 300, inDays(20)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.publicationStatus").value("DRAFT"))
                .andExpect(jsonPath("$.status").value("SCHEDULED")).andReturn()).get("id").asText();

        mvc.perform(get("/api/v1/events/" + id)).andExpect(status().isNotFound());
        perform(get("/api/v1/events/" + id), customer(), null).andExpect(status().isNotFound());
        perform(get("/api/v1/events/" + id), organizer.actor(), null).andExpect(status().isOk())
                .andExpect(jsonPath("$.event.title").value("Draft Show"));
    }

    @Test
    void invalidDatesAndVenueOverflowAreRejected() throws Exception {
        OrganizerActor organizer = verifiedOrganizer();
        Venue venue = venue(100);
        Map<String, Object> badDates = eventBody("Bad dates", venue.getId(), 50, inDays(5));
        badDates.put("endsAt", inDays(4).toString());
        perform(post("/api/v1/events"), organizer.actor(), badDates)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_EVENT_DATES"));

        perform(post("/api/v1/events"), organizer.actor(), eventBody("Too big", venue.getId(), 101, inDays(5)))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("CAPACITY_EXCEEDS_VENUE"));
    }

    @Test
    void unverifiedOrganizersCannotCreateEvents() throws Exception {
        Actor pending = newUser(com.eventsphere.entity.enums.RoleName.ORGANIZER);
        perform(post("/api/v1/events"), pending, eventBody("Nope", venue(100).getId(), 10, inDays(5)))
                .andExpect(status().isForbidden());
    }

    @Test
    void organizersCanOnlyManageTheirOwnEvents() throws Exception {
        OrganizerActor owner = verifiedOrganizer();
        OrganizerActor other = verifiedOrganizer();
        Event event = event(owner, 100, PublicationStatus.DRAFT);
        Map<String, Object> update = eventBody("Hijacked", event.getVenue().getId(), 100, inDays(12));

        perform(put("/api/v1/events/" + event.getId()), other.actor(), update).andExpect(status().isForbidden());
        perform(post("/api/v1/events/" + event.getId() + "/publish"), other.actor(), null).andExpect(status().isForbidden());
        perform(post("/api/v1/events/" + event.getId() + "/cancel"), other.actor(), Map.of("reason", "x"))
                .andExpect(status().isForbidden());

        update.put("title", "Renamed by owner");
        perform(put("/api/v1/events/" + event.getId()), owner.actor(), update).andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("Renamed by owner"));

        update.put("title", "Renamed by admin");
        perform(put("/api/v1/events/" + event.getId()), admin(), update).andExpect(status().isOk());
    }

    @Test
    void publishingRequiresTicketCategoriesAndMakesTheEventDiscoverable() throws Exception {
        OrganizerActor organizer = verifiedOrganizer();
        Event event = event(organizer, 100, PublicationStatus.DRAFT);

        perform(post("/api/v1/events/" + event.getId() + "/publish"), organizer.actor(), null)
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("NO_TICKET_CATEGORIES"));

        ticketCategory(event, "45.00", 50, 4);
        perform(post("/api/v1/events/" + event.getId() + "/publish"), organizer.actor(), null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.publicationStatus").value("PUBLISHED"));

        mvc.perform(get("/api/v1/events").param("q", event.getTitle().substring(6, 20)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].fromPrice").value(45.0));
        mvc.perform(get("/api/v1/events/" + event.getId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.bookingOpen").value(true))
                .andExpect(jsonPath("$.ticketCategories.length()").value(1));

        perform(post("/api/v1/events/" + event.getId() + "/unpublish"), organizer.actor(), null).andExpect(status().isOk());
        mvc.perform(get("/api/v1/events/" + event.getId())).andExpect(status().isNotFound());
    }

    @Test
    void discoveryFiltersByCityPriceAndCategory() throws Exception {
        OrganizerActor organizer = verifiedOrganizer();
        Event cheap = publishedEvent(organizer, 100);
        Event pricey = publishedEvent(organizer, 100);
        ticketCategory(cheap, "10.00", 10, 2);
        ticketCategory(pricey, "500.00", 10, 2);
        String organizerId = organizer.organizer().getId().toString();

        mvc.perform(get("/api/v1/events").param("organizerId", organizerId).param("maxPrice", "100"))
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].id").value(cheap.getId().toString()));
        mvc.perform(get("/api/v1/events").param("organizerId", organizerId).param("sort", "-price"))
                .andExpect(jsonPath("$.content[0].id").value(pricey.getId().toString()));
        mvc.perform(get("/api/v1/events").param("organizerId", organizerId).param("city", "TESTVILLE").param("category", "concert"))
                .andExpect(jsonPath("$.totalElements").value(2));
        mvc.perform(get("/api/v1/events").param("organizerId", organizerId).param("category", "SPORTS"))
                .andExpect(jsonPath("$.totalElements").value(0));
    }

    @Test
    void cancelledEventsLeaveDiscoveryAndRejectNewBookings() throws Exception {
        OrganizerActor organizer = verifiedOrganizer();
        Event event = publishedEvent(organizer, 100);
        var category = ticketCategory(event, "20.00", 10, 2);

        perform(post("/api/v1/events/" + event.getId() + "/cancel"), organizer.actor(), Map.of("reason", "Weather"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"));
        perform(post("/api/v1/events/" + event.getId() + "/cancel"), organizer.actor(), Map.of("reason", "again"))
                .andExpect(status().isConflict());

        mvc.perform(get("/api/v1/events").param("organizerId", organizer.organizer().getId().toString()))
                .andExpect(jsonPath("$.totalElements").value(0));
        perform(post("/api/v1/bookings"), customer(), Map.of("eventId", event.getId().toString(),
                "items", java.util.List.of(Map.of("ticketCategoryId", category.getId().toString(), "quantity", 1))))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("EVENT_CANCELLED"));
    }
}
