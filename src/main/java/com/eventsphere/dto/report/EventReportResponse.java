package com.eventsphere.dto.report;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

public record EventReportResponse(UUID eventId, String title, int capacity, BookingCounts bookings, long ticketsSold,
                                  long ticketsRemaining, long attendance, double attendanceRate,
                                  BigDecimal grossRevenue, BigDecimal refundedAmount, List<CategoryBreakdown> categories) {

    public record CategoryBreakdown(UUID ticketCategoryId, String name, BigDecimal price, int totalQuantity,
                                    int remainingQuantity, long ticketsSold, BigDecimal revenue) {
    }
}
