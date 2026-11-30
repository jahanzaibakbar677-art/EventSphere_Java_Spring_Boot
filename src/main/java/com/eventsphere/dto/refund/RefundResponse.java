package com.eventsphere.dto.refund;

import com.eventsphere.entity.enums.RefundStatus;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record RefundResponse(UUID id, UUID bookingId, String bookingReference, UUID paymentId, BigDecimal amount,
                             String reason, RefundStatus status, String decisionNote, Instant requestedAt,
                             Instant decidedAt, Instant processedAt) {
}
