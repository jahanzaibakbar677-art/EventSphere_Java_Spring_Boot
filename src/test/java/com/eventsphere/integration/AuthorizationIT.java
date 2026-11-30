package com.eventsphere.integration;

import com.eventsphere.support.AbstractIntegrationTest;
import org.junit.jupiter.api.Test;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Role-based endpoint protection, independent of business data. */
class AuthorizationIT extends AbstractIntegrationTest {

    @Test
    void anonymousUsersCanOnlyReachPublicEndpoints() throws Exception {
        mvc.perform(get("/api/v1/events")).andExpect(status().isOk());
        mvc.perform(get("/api/v1/event-categories")).andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(8));
        mvc.perform(get("/api/v1/venues")).andExpect(status().isOk());
        mvc.perform(get("/actuator/health/liveness")).andExpect(status().isOk());

        mvc.perform(get("/api/v1/bookings")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/v1/tickets")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/v1/manage/events")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/v1/reports/admin")).andExpect(status().isUnauthorized());
    }

    @Test
    void customersCannotUseOrganizerOrAdministratorOperations() throws Exception {
        Actor customer = customer();
        perform(post("/api/v1/events"), customer, java.util.Map.of("title", "x")).andExpect(status().isForbidden());
        perform(get("/api/v1/manage/events"), customer, null).andExpect(status().isForbidden());
        perform(get("/api/v1/admin/users"), customer, null).andExpect(status().isForbidden());
        perform(get("/api/v1/admin/audit-logs"), customer, null).andExpect(status().isForbidden());
        perform(get("/api/v1/reports/admin"), customer, null).andExpect(status().isForbidden());
        perform(get("/api/v1/reports/organizer"), customer, null).andExpect(status().isForbidden());
        perform(post("/api/v1/tickets/verify"), customer, java.util.Map.of("token", "abc.def"))
                .andExpect(status().isForbidden());
    }

    @Test
    void organizersCannotUseAdministratorOperations() throws Exception {
        OrganizerActor organizer = verifiedOrganizer();
        perform(get("/api/v1/admin/users"), organizer.actor(), null).andExpect(status().isForbidden());
        perform(get("/api/v1/reports/admin"), organizer.actor(), null).andExpect(status().isForbidden());
        perform(get("/api/v1/organizers"), organizer.actor(), null).andExpect(status().isForbidden());
        perform(get("/api/v1/reports/organizer"), organizer.actor(), null).andExpect(status().isOk());
    }

    @Test
    void administratorsCanReachAdministrativeEndpoints() throws Exception {
        Actor admin = admin();
        perform(get("/api/v1/admin/users"), admin, null).andExpect(status().isOk());
        perform(get("/api/v1/admin/audit-logs"), admin, null).andExpect(status().isOk());
        perform(get("/api/v1/reports/admin"), admin, null).andExpect(status().isOk())
                .andExpect(jsonPath("$.bookings.total").isNumber());
        perform(get("/api/v1/organizers"), admin, null).andExpect(status().isOk());
    }

    @Test
    void organizerApplicationIsApprovedByAdministratorAndGrantsOrganizerRole() throws Exception {
        Actor applicant = customer();
        String id = read(perform(post("/api/v1/organizers"), applicant,
                java.util.Map.of("businessName", "Fresh Events", "businessEmail", "fresh@test.dev"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.verificationStatus").value("PENDING")).andReturn()).get("id").asText();

        perform(post("/api/v1/organizers/" + id + "/verification"), applicant, java.util.Map.of("approve", true))
                .andExpect(status().isForbidden());
        perform(post("/api/v1/organizers/" + id + "/verification"), admin(), java.util.Map.of("approve", true))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.verificationStatus").value("VERIFIED"));

        // roles are re-read from the database on every request, so the same token now has ORGANIZER rights
        perform(get("/api/v1/manage/events"), applicant, null).andExpect(status().isOk());
    }
}
