package com.eventsphere.dto.payment;

import jakarta.validation.constraints.Size;

public record SimulateFailureRequest(@Size(max = 255) String reason) {
}
