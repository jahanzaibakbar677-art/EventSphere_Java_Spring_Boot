package com.eventsphere.support;

import com.eventsphere.config.AppProperties;

import java.time.Duration;

public final class TestProperties {

    public static final String JWT_SECRET = "dGVzdC1vbmx5LWV2ZW50c3BoZXJlLWp3dC1zZWNyZXQta2V5LTAxMjM0NTY3ODk=";
    public static final String TICKET_SECRET = "dGVzdC1vbmx5LXRpY2tldC10b2tlbi1zZWNyZXQta2V5LTAxMjM0NTY3ODk=";

    private TestProperties() {
    }

    public static AppProperties withSecrets(String jwtSecret, String ticketSecret) {
        return new AppProperties(
                new AppProperties.Security(new AppProperties.Jwt(jwtSecret, Duration.ofMinutes(15), Duration.ofDays(7), "eventsphere"),
                        ticketSecret),
                new AppProperties.Booking(Duration.ofMinutes(15), 60_000, 100),
                new AppProperties.Notifications(30_000, 50, "no-reply@test"),
                new AppProperties.Reminders("-", Duration.ofHours(24)),
                "http://localhost:8080");
    }

    public static AppProperties defaults() {
        return withSecrets(JWT_SECRET, TICKET_SECRET);
    }
}
