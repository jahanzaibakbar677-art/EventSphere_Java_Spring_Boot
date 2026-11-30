package com.eventsphere.mapper;

import com.eventsphere.dto.user.UserResponse;
import com.eventsphere.entity.User;

public final class UserMapper {

    private UserMapper() {
    }

    public static UserResponse toResponse(User user) {
        return new UserResponse(user.getId(), user.getEmail(), user.getFullName(), user.getPhone(), user.getStatus(),
                user.roleNames(), user.getCreatedAt());
    }
}
