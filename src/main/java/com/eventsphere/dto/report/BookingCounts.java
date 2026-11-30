package com.eventsphere.dto.report;

public record BookingCounts(long total, long pending, long confirmed, long cancelled, long expired, long refunded) {
}
