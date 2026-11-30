package com.eventsphere.dto.ticket;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record VerifyTicketRequest(@NotBlank @Size(max = 200) String token) {
}
