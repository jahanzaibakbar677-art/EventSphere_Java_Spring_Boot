package com.eventsphere.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

/** Strongly typed application settings bound from the {@code eventsphere.*} namespace. */
@ConfigurationProperties(prefix = "eventsphere")
public record AppProperties(
        Security security,
        Booking booking,
        Notifications notifications,
        Reminders reminders,
        String publicBaseUrl) {

    public record Security(Jwt jwt, String ticketTokenSecret) {
    }

    public record Jwt(String secret, Duration accessTokenTtl, Duration refreshTokenTtl, String issuer) {
    }

    public record Booking(Duration reservationTtl, long expiryJobIntervalMs, int expiryBatchSize) {
    }

    public record Notifications(long dispatchIntervalMs, int batchSize, String mailFrom) {
    }

    public record Reminders(String cron, Duration leadTime) {
    }
}
