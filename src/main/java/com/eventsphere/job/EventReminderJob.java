package com.eventsphere.job;

import com.eventsphere.config.AppProperties;
import com.eventsphere.entity.Event;
import com.eventsphere.notification.NotificationService;
import com.eventsphere.repository.BookingRepository;
import com.eventsphere.repository.EventRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

/**
 * Prepares reminder notifications for confirmed attendees of events starting within the lead time.
 * Idempotent: a unique index guarantees one reminder per user per event.
 */
@Component
public class EventReminderJob {

    private static final Logger log = LoggerFactory.getLogger(EventReminderJob.class);

    private final EventRepository eventRepository;
    private final BookingRepository bookingRepository;
    private final NotificationService notificationService;
    private final Duration leadTime;
    private final Clock clock;

    public EventReminderJob(EventRepository eventRepository, BookingRepository bookingRepository,
                            NotificationService notificationService, AppProperties properties, Clock clock) {
        this.eventRepository = eventRepository;
        this.bookingRepository = bookingRepository;
        this.notificationService = notificationService;
        this.leadTime = properties.reminders().leadTime();
        this.clock = clock;
    }

    @Scheduled(cron = "${eventsphere.reminders.cron}", zone = "UTC")
    public void run() {
        Instant now = clock.instant();
        int created = 0;
        for (UUID eventId : eventRepository.findPublishedStartingBetween(now, now.plus(leadTime))) {
            Event event = eventRepository.findById(eventId).orElse(null);
            if (event == null) {
                continue;
            }
            for (UUID customerId : bookingRepository.findConfirmedCustomerIds(eventId)) {
                if (notificationService.createReminderIfAbsent(customerId, eventId, "Upcoming: " + event.getTitle(),
                        event.getTitle() + " starts at " + event.getStartsAt() + ". Have your tickets ready.")) {
                    created++;
                }
            }
        }
        if (created > 0) {
            log.info("Prepared {} event reminder(s)", created);
        }
    }
}
