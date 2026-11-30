package com.eventsphere.integration;

import com.eventsphere.entity.Event;
import com.eventsphere.entity.TicketCategory;
import com.eventsphere.notification.NotificationService;
import com.eventsphere.service.AuditActions;
import com.eventsphere.support.AbstractIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.UUID;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class NotificationAndAuditIT extends AbstractIntegrationTest {

    @Autowired
    private NotificationService notificationService;

    /** Notifications are written asynchronously after commit, so poll briefly. */
    private void await(Supplier<Boolean> condition) throws InterruptedException {
        long deadline = System.currentTimeMillis() + 10_000;
        while (System.currentTimeMillis() < deadline) {
            if (condition.get()) {
                return;
            }
            Thread.sleep(100);
        }
        throw new AssertionError("condition not met within 10s");
    }

    private long notifications(UUID userId, String type) {
        return count("SELECT count(*) FROM notifications WHERE user_id = ? AND type = ?", userId, type);
    }

    @Test
    void bookingWorkflowProducesNotificationsAndAuditTrail() throws Exception {
        OrganizerActor organizer = verifiedOrganizer();
        Event event = publishedEvent(organizer, 100);
        TicketCategory category = ticketCategory(event, "10.00", 10, 4);
        Actor buyer = customer();
        String bookingId = confirmedBooking(buyer, event.getId(), category.getId(), 2).get("id").asText();

        await(() -> notifications(buyer.id(), "TICKETS_ISSUED") == 1
                && notifications(buyer.id(), "BOOKING_CONFIRMED") == 1
                && notifications(buyer.id(), "PAYMENT_SUCCESS") == 1
                && notifications(buyer.id(), "BOOKING_CREATED") == 1);

        // the dispatcher delivers pending notifications through the (logging) e-mail sender
        notificationService.pendingIds(1000).forEach(notificationService::dispatch);
        assertEquals(0L, count("SELECT count(*) FROM notifications WHERE user_id = ? AND status = 'PENDING'", buyer.id()));
        perform(get("/api/v1/notifications"), buyer, null).andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].deliveryStatus").value("SENT"));

        for (String action : new String[]{AuditActions.BOOKING_CREATED, AuditActions.BOOKING_CONFIRMED, AuditActions.TICKETS_ISSUED}) {
            long count = count("SELECT count(*) FROM audit_logs WHERE action = ? AND entity_id = ?", action, bookingId);
            assertEquals(1L, count, action);
        }
        String audit = perform(get("/api/v1/admin/audit-logs").param("entityId", bookingId), admin(), null)
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertTrue(audit.contains("BOOKING_CREATED"));
        assertTrue(!audit.toLowerCase().contains("password") && !audit.contains("verificationToken"),
                "audit API must not expose secrets");
    }
}
