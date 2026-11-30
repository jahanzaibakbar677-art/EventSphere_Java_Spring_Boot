package com.eventsphere.repository;

import com.eventsphere.entity.EventCategory;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface EventCategoryRepository extends JpaRepository<EventCategory, UUID> {

    Optional<EventCategory> findByCodeIgnoreCase(String code);

    List<EventCategory> findAllByOrderByNameAsc();
}
