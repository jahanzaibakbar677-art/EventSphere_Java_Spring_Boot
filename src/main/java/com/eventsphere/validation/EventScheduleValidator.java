package com.eventsphere.validation;

import com.eventsphere.exception.BadRequestException;
import com.eventsphere.exception.BusinessRuleException;
import org.springframework.stereotype.Component;

import java.time.Instant;

/** Business validation of event and ticket-sale time windows. */
@Component
public class EventScheduleValidator {

    public void validateEventSchedule(Instant startsAt, Instant endsAt, Instant bookingOpensAt,
                                      Instant bookingClosesAt, Instant now) {
        if (!endsAt.isAfter(startsAt)) {
            throw new BadRequestException("INVALID_EVENT_DATES", "Event end must be after its start");
        }
        if (!bookingClosesAt.isAfter(bookingOpensAt)) {
            throw new BadRequestException("INVALID_BOOKING_WINDOW", "Booking closing time must be after booking opening time");
        }
        if (bookingClosesAt.isAfter(endsAt)) {
            throw new BadRequestException("INVALID_BOOKING_WINDOW", "Booking cannot close after the event has ended");
        }
        if (!startsAt.isAfter(now)) {
            throw new BusinessRuleException("EVENT_IN_PAST", "Event must start in the future");
        }
    }

    public void validateSalesWindow(Instant salesStartsAt, Instant salesEndsAt, Instant bookingClosesAt) {
        if (!salesEndsAt.isAfter(salesStartsAt)) {
            throw new BadRequestException("INVALID_SALES_WINDOW", "Sales end must be after sales start");
        }
        if (salesEndsAt.isAfter(bookingClosesAt)) {
            throw new BadRequestException("INVALID_SALES_WINDOW", "Ticket sales cannot end after event booking closes");
        }
    }
}
