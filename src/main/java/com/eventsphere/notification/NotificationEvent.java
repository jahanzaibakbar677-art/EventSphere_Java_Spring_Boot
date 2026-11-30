package com.eventsphere.notification;

import com.eventsphere.entity.enums.NotificationType;

import java.util.UUID;

/**
 * Application event published by business services. It is handled after the surrounding
 * transaction commits, so a rolled-back booking never produces a "confirmed" notification.
 */
public record NotificationEvent(UUID userId, NotificationType type, String title, String message, UUID referenceId) {
}
