package com.eventsphere.mapper;

import com.eventsphere.dto.payment.PaymentResponse;
import com.eventsphere.entity.Payment;

public final class PaymentMapper {

    private PaymentMapper() {
    }

    public static PaymentResponse toResponse(Payment p) {
        return new PaymentResponse(p.getId(), p.getReference(), p.getBooking().getId(), p.getBooking().getReference(),
                p.getAmount(), p.getCurrency(), p.getStatus(), p.getGatewayReference(), p.getFailureReason(),
                p.getProcessedAt(), p.getCreatedAt());
    }
}
