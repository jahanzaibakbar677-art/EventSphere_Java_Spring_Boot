package com.eventsphere.repository;

import com.eventsphere.entity.Notification;
import com.eventsphere.entity.enums.NotificationStatus;
import com.eventsphere.entity.enums.NotificationType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface NotificationRepository extends JpaRepository<Notification, UUID> {

    Page<Notification> findByUserIdOrderByCreatedAtDesc(UUID userId, Pageable pageable);

    List<Notification> findByStatusOrderByCreatedAtAsc(NotificationStatus status, Pageable pageable);

    boolean existsByUserIdAndTypeAndReferenceId(UUID userId, NotificationType type, UUID referenceId);

    long countByUserIdAndType(UUID userId, NotificationType type);
}
