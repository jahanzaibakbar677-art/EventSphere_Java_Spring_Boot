package com.eventsphere.dto.payment;

import com.eventsphere.entity.enums.PaymentStatus;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record PaymentResponse(UUID id, String reference, UUID bookingId, String bookingReference, BigDecimal amount,
                              String currency, PaymentStatus status, String gatewayReference, String failureReason,
                              Instant processedAt, Instant createdAt) {
}
