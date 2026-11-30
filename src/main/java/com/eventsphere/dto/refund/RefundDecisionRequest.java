package com.eventsphere.dto.refund;

import jakarta.validation.constraints.Size;

public record RefundDecisionRequest(@Size(max = 500) String note) {
}
