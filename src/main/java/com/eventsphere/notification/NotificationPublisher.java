package com.eventsphere.notification;

import com.eventsphere.entity.enums.NotificationType;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;

import java.util.UUID;

/** Thin facade so business services do not depend on notification internals. */
@Component
public class NotificationPublisher {

    private final ApplicationEventPublisher publisher;

    public NotificationPublisher(ApplicationEventPublisher publisher) {
        this.publisher = publisher;
    }

    public void publish(UUID userId, NotificationType type, String title, String message, UUID referenceId) {
        publisher.publishEvent(new NotificationEvent(userId, type, title, message, referenceId));
    }
}
