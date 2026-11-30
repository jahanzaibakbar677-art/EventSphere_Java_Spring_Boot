package com.eventsphere.job;

import com.eventsphere.repository.RefreshTokenRepository;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.temporal.ChronoUnit;

/** Housekeeping: deletes refresh tokens that expired more than 30 days ago. */
@Component
public class RefreshTokenCleanupJob {

    private final RefreshTokenRepository repository;
    private final Clock clock;

    public RefreshTokenCleanupJob(RefreshTokenRepository repository, Clock clock) {
        this.repository = repository;
        this.clock = clock;
    }

    @Scheduled(cron = "0 30 3 * * *", zone = "UTC")
    @Transactional
    public void run() {
        repository.deleteExpiredBefore(clock.instant().minus(30, ChronoUnit.DAYS));
    }
}
