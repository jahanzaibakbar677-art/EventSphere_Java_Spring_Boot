package com.eventsphere.job;

import com.eventsphere.config.AppProperties;
import com.eventsphere.notification.NotificationService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.UUID;

/** Delivers PENDING notifications through the EmailSender (an outbox-style worker). */
@Component
public class NotificationDispatchJob {

    private static final Logger log = LoggerFactory.getLogger(NotificationDispatchJob.class);

    private final NotificationService notificationService;
    private final int batchSize;

    public NotificationDispatchJob(NotificationService notificationService, AppProperties properties) {
        this.notificationService = notificationService;
        this.batchSize = properties.notifications().batchSize();
    }

    @Scheduled(fixedDelayString = "${eventsphere.notifications.dispatch-interval-ms}",
            initialDelayString = "${eventsphere.notifications.dispatch-interval-ms}")
    public void run() {
        for (UUID id : notificationService.pendingIds(batchSize)) {
            try {
                notificationService.dispatch(id);
            } catch (RuntimeException e) {
                log.error("Notification dispatch failed for {}", id, e);
            }
        }
    }
}
