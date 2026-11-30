package com.eventsphere.repository;

import com.eventsphere.entity.Organizer;
import com.eventsphere.entity.enums.VerificationStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface OrganizerRepository extends JpaRepository<Organizer, UUID> {

    @EntityGraph(attributePaths = "user")
    Optional<Organizer> findByUser_Id(UUID userId);

    boolean existsByUser_Id(UUID userId);

    @EntityGraph(attributePaths = "user")
    Page<Organizer> findByVerificationStatus(VerificationStatus status, Pageable pageable);

    @EntityGraph(attributePaths = "user")
    Page<Organizer> findAllBy(Pageable pageable);
}
