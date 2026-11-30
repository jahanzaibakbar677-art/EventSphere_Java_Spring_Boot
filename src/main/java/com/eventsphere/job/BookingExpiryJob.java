package com.eventsphere.job;

import com.eventsphere.config.AppProperties;
import com.eventsphere.service.BookingExpirationService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.UUID;

/**
 * Releases inventory held by unpaid reservations whose TTL has passed. Each booking is expired in its
 * own transaction under a row lock, so the job is safe to run on several instances at once.
 */
@Component
public class BookingExpiryJob {

    private static final Logger log = LoggerFactory.getLogger(BookingExpiryJob.class);

    private final BookingExpirationService expirationService;
    private final int batchSize;

    public BookingExpiryJob(BookingExpirationService expirationService, AppProperties properties) {
        this.expirationService = expirationService;
        this.batchSize = properties.booking().expiryBatchSize();
    }

    @Scheduled(fixedDelayString = "${eventsphere.booking.expiry-job-interval-ms}",
            initialDelayString = "${eventsphere.booking.expiry-job-interval-ms}")
    public void run() {
        List<UUID> due = expirationService.findExpiredIds(batchSize);
        int expired = 0;
        for (UUID bookingId : due) {
            try {
                if (expirationService.expireIfDue(bookingId)) {
                    expired++;
                }
            } catch (RuntimeException e) {
                log.error("Failed to expire booking {}", bookingId, e);
            }
        }
        if (expired > 0) {
            log.info("Expired {} unpaid reservation(s)", expired);
        }
    }
}
