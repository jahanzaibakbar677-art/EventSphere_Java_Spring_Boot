package com.eventsphere.dto.refund;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.UUID;

public record CreateRefundRequest(@NotNull UUID bookingId, @NotBlank @Size(max = 500) String reason) {
}
