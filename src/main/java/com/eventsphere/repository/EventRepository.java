package com.eventsphere.repository;

import com.eventsphere.entity.Event;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface EventRepository extends JpaRepository<Event, UUID>, JpaSpecificationExecutor<Event> {

    /** Discovery/management listing: fetches the associations needed for summaries in one query. */
    @Override
    @EntityGraph(attributePaths = {"organizer", "category", "venue"})
    Page<Event> findAll(Specification<Event> spec, Pageable pageable);

    @Query("""
            select coalesce(max(e.capacity), 0) from Event e
            where e.venue.id = :venueId and e.status = com.eventsphere.entity.enums.EventStatus.SCHEDULED
            """)
    int maxScheduledCapacityAtVenue(@Param("venueId") UUID venueId);

    @EntityGraph(attributePaths = {"organizer", "organizer.user", "category", "venue"})
    @Query("select e from Event e where e.id = :id")
    Optional<Event> findDetailedById(@Param("id") UUID id);

    /** Serialises state changes on one event (e.g. cancellation vs. ticket category edits). */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select e from Event e where e.id = :id")
    Optional<Event> lockById(@Param("id") UUID id);

    /**
     * Shared row lock taken by booking creation. Many bookings can hold it at once, but it conflicts with
     * the exclusive lock taken by cancel/unpublish, so no booking can slip in while an event is being
     * cancelled (and a booking that waited sees the new status).
     */
    @Lock(LockModeType.PESSIMISTIC_READ)
    @Query("select e from Event e where e.id = :id")
    Optional<Event> lockForBookingById(@Param("id") UUID id);

    @Query("""
            select e.id from Event e
            where e.status = com.eventsphere.entity.enums.EventStatus.SCHEDULED
              and e.publicationStatus = com.eventsphere.entity.enums.PublicationStatus.PUBLISHED
              and e.startsAt between :from and :to
            """)
    List<UUID> findPublishedStartingBetween(@Param("from") Instant from, @Param("to") Instant to);

    @Query("select min(tc.price) from TicketCategory tc where tc.event.id = :eventId and tc.active = true")
    Optional<BigDecimal> findMinActivePrice(@Param("eventId") UUID eventId);
}
