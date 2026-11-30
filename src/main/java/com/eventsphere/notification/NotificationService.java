package com.eventsphere.notification;

import com.eventsphere.dto.common.PageResponse;
import com.eventsphere.dto.notification.NotificationResponse;
import com.eventsphere.entity.Notification;
import com.eventsphere.entity.User;
import com.eventsphere.entity.enums.NotificationStatus;
import com.eventsphere.entity.enums.NotificationType;
import com.eventsphere.exception.NotFoundException;
import com.eventsphere.mapper.NotificationMapper;
import com.eventsphere.repository.NotificationRepository;
import com.eventsphere.repository.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.util.List;
import java.util.UUID;

@Service
public class NotificationService {

    static final int MAX_DELIVERY_ATTEMPTS = 5;
    private static final Logger log = LoggerFactory.getLogger(NotificationService.class);

    private final NotificationRepository notificationRepository;
    private final UserRepository userRepository;
    private final EmailSender emailSender;
    private final Clock clock;

    public NotificationService(NotificationRepository notificationRepository, UserRepository userRepository,
                               EmailSender emailSender, Clock clock) {
        this.notificationRepository = notificationRepository;
        this.userRepository = userRepository;
        this.emailSender = emailSender;
        this.clock = clock;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void create(NotificationEvent event) {
        notificationRepository.save(new Notification(event.userId(), event.type(), event.title(), event.message(),
                event.referenceId()));
    }

    /** Idempotent creation used by the reminder job (backed by a partial unique index). */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public boolean createReminderIfAbsent(UUID userId, UUID eventId, String title, String message) {
        if (notificationRepository.existsByUserIdAndTypeAndReferenceId(userId, NotificationType.EVENT_REMINDER, eventId)) {
            return false;
        }
        try {
            notificationRepository.saveAndFlush(new Notification(userId, NotificationType.EVENT_REMINDER, title, message, eventId));
            return true;
        } catch (DataIntegrityViolationException duplicate) {
            return false;
        }
    }

    @Transactional(readOnly = true)
    public PageResponse<NotificationResponse> listForUser(UUID userId, Pageable pageable) {
        return PageResponse.of(notificationRepository.findByUserIdOrderByCreatedAtDesc(userId, pageable),
                NotificationMapper::toResponse);
    }

    @Transactional
    public NotificationResponse markRead(UUID notificationId, UUID userId) {
        Notification notification = notificationRepository.findById(notificationId)
                .filter(n -> n.getUserId().equals(userId))
                .orElseThrow(() -> new NotFoundException("Notification", notificationId));
        notification.markRead(clock.instant());
        return NotificationMapper.toResponse(notification);
    }

    @Transactional(readOnly = true)
    public List<UUID> pendingIds(int batchSize) {
        return notificationRepository.findByStatusOrderByCreatedAtAsc(NotificationStatus.PENDING, PageRequest.of(0, batchSize))
                .stream().map(Notification::getId).toList();
    }

    /** Delivers one notification by e-mail in its own transaction. */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void dispatch(UUID notificationId) {
        Notification notification = notificationRepository.findById(notificationId).orElse(null);
        if (notification == null || notification.getStatus() != NotificationStatus.PENDING) {
            return;
        }
        User user = userRepository.findById(notification.getUserId()).orElse(null);
        if (user == null) {
            notification.markAttemptFailed(0);
            return;
        }
        try {
            emailSender.send(user.getEmail(), notification.getTitle(), notification.getMessage());
            notification.markSent(clock.instant());
        } catch (RuntimeException e) {
            log.warn("Delivery attempt failed for notification {}", notificationId, e);
            notification.markAttemptFailed(MAX_DELIVERY_ATTEMPTS);
        }
    }
}
