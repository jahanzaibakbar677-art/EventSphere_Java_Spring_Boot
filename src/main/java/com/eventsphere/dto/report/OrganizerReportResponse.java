package com.eventsphere.dto.report;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

public record OrganizerReportResponse(UUID organizerId, long totalEvents, long publishedEvents, long cancelledEvents,
                                      BookingCounts bookings, long ticketsSold, long ticketsRemaining,
                                      long ticketsCheckedIn, BigDecimal grossRevenue, BigDecimal refundedAmount,
                                      BigDecimal netRevenue, List<EventRevenue> revenueByEvent) {
}
