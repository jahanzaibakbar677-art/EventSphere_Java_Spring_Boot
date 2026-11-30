package com.eventsphere.dto.user;

import com.eventsphere.entity.enums.UserStatus;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record UpdateUserStatusRequest(@NotNull UserStatus status, @Size(max = 500) String reason) {
}
