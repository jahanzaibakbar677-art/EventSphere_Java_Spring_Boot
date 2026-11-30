package com.eventsphere.dto.notification;

import com.eventsphere.entity.enums.NotificationStatus;
import com.eventsphere.entity.enums.NotificationType;

import java.time.Instant;
import java.util.UUID;

public record NotificationResponse(UUID id, NotificationType type, String title, String message, UUID referenceId,
                                   NotificationStatus deliveryStatus, boolean read, Instant createdAt) {
}
