package com.eventsphere.dto.user;

import com.eventsphere.entity.enums.RoleName;
import com.eventsphere.entity.enums.UserStatus;

import java.time.Instant;
import java.util.Set;
import java.util.UUID;

public record UserResponse(UUID id, String email, String fullName, String phone, UserStatus status,
                           Set<RoleName> roles, Instant createdAt) {
}
