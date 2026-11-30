package com.eventsphere.dto.report;

import java.math.BigDecimal;
import java.util.UUID;

public record EventRevenue(UUID eventId, String title, long ticketsSold, BigDecimal revenue) {
}
