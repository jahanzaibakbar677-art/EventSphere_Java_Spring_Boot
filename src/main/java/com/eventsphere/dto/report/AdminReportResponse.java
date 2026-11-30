package com.eventsphere.dto.report;

import java.math.BigDecimal;
import java.util.List;

public record AdminReportResponse(long totalUsers, long totalOrganizers, long pendingOrganizerApplications,
                                  long totalEvents, long publishedEvents, BookingCounts bookings, long ticketsSold,
                                  BigDecimal grossRevenue, RefundSummary refunds, List<EventRevenue> popularEvents,
                                  List<MonthlyBookings> monthlyBookings) {

    public record RefundSummary(long requested, long approved, long rejected, long processed, BigDecimal processedAmount) {
    }

    public record MonthlyBookings(String month, long bookings, long confirmed, BigDecimal revenue) {
    }
}
