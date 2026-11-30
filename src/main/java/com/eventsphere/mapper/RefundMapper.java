package com.eventsphere.mapper;

import com.eventsphere.dto.refund.RefundResponse;
import com.eventsphere.entity.Refund;

public final class RefundMapper {

    private RefundMapper() {
    }

    public static RefundResponse toResponse(Refund r) {
        return new RefundResponse(r.getId(), r.getBooking().getId(), r.getBooking().getReference(),
                r.getPayment().getId(), r.getAmount(), r.getReason(), r.getStatus(), r.getDecisionNote(),
                r.getRequestedAt(), r.getDecidedAt(), r.getProcessedAt());
    }
}
