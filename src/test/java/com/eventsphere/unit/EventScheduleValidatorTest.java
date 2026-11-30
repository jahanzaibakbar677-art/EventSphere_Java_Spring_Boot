package com.eventsphere.unit;

import com.eventsphere.exception.ApiException;
import com.eventsphere.exception.BadRequestException;
import com.eventsphere.exception.BusinessRuleException;
import com.eventsphere.validation.EventScheduleValidator;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class EventScheduleValidatorTest {

    private final EventScheduleValidator validator = new EventScheduleValidator();
    private final Instant now = Instant.parse("2026-06-01T00:00:00Z");
    private final Instant start = now.plus(Duration.ofDays(10));
    private final Instant end = start.plus(Duration.ofHours(4));

    @Test
    void validScheduleIsAccepted() {
        assertDoesNotThrow(() -> validator.validateEventSchedule(start, end, now, start, now));
    }

    @Test
    void endMustBeAfterStart() {
        ApiException ex = assertThrows(BadRequestException.class,
                () -> validator.validateEventSchedule(start, start, now, start, now));
        assertEquals("INVALID_EVENT_DATES", ex.getCode());
    }

    @Test
    void bookingMustCloseAfterItOpens() {
        ApiException ex = assertThrows(BadRequestException.class,
                () -> validator.validateEventSchedule(start, end, start, now, now));
        assertEquals("INVALID_BOOKING_WINDOW", ex.getCode());
    }

    @Test
    void bookingCannotCloseAfterEventEnds() {
        ApiException ex = assertThrows(BadRequestException.class,
                () -> validator.validateEventSchedule(start, end, now, end.plusSeconds(1), now));
        assertEquals("INVALID_BOOKING_WINDOW", ex.getCode());
    }

    @Test
    void eventMustStartInTheFuture() {
        ApiException ex = assertThrows(BusinessRuleException.class,
                () -> validator.validateEventSchedule(now.minusSeconds(60), end, now.minusSeconds(120), now.minusSeconds(61), now));
        assertEquals("EVENT_IN_PAST", ex.getCode());
    }

    @Test
    void salesWindowMustBeOrderedAndCloseBeforeBookingCloses() {
        assertThrows(BadRequestException.class, () -> validator.validateSalesWindow(start, now, start));
        assertThrows(BadRequestException.class, () -> validator.validateSalesWindow(now, end, start));
        assertDoesNotThrow(() -> validator.validateSalesWindow(now, start, start));
    }
}
