package com.eventsphere.mapper;

import com.eventsphere.dto.notification.NotificationResponse;
import com.eventsphere.entity.Notification;

public final class NotificationMapper {

    private NotificationMapper() {
    }

    public static NotificationResponse toResponse(Notification n) {
        return new NotificationResponse(n.getId(), n.getType(), n.getTitle(), n.getMessage(), n.getReferenceId(),
                n.getStatus(), n.getReadAt() != null, n.getCreatedAt());
    }
}
