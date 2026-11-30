package com.eventsphere.repository;

import com.eventsphere.entity.Ticket;
import com.eventsphere.entity.enums.TicketStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface TicketRepository extends JpaRepository<Ticket, UUID> {

    @EntityGraph(attributePaths = {"event", "event.venue", "event.organizer", "ticketCategory", "booking", "customer"})
    @Query("select t from Ticket t where t.id = :id")
    Optional<Ticket> findDetailedById(@Param("id") UUID id);

    @EntityGraph(attributePaths = {"event", "event.venue", "ticketCategory", "booking"})
    Page<Ticket> findByCustomer_Id(UUID customerId, Pageable pageable);

    @EntityGraph(attributePaths = {"event", "event.venue", "ticketCategory", "booking", "customer"})
    Page<Ticket> findByEvent_Id(UUID eventId, Pageable pageable);

    @EntityGraph(attributePaths = {"event", "event.venue", "ticketCategory", "booking", "customer"})
    Page<Ticket> findByEvent_IdAndStatus(UUID eventId, TicketStatus status, Pageable pageable);

    List<Ticket> findByBooking_Id(UUID bookingId);

    long countByBooking_Id(UUID bookingId);

    long countByBooking_IdAndStatus(UUID bookingId, TicketStatus status);

    /**
     * Atomic check-in: only a VALID ticket can become USED, so two scanners racing on the same
     * ticket can never both succeed.
     */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("""
            update Ticket t
               set t.status = com.eventsphere.entity.enums.TicketStatus.USED,
                   t.checkedInAt = :now, t.checkedInBy = :actorId, t.version = t.version + 1
             where t.id = :id and t.status = com.eventsphere.entity.enums.TicketStatus.VALID
            """)
    int checkIn(@Param("id") UUID id, @Param("actorId") UUID actorId, @Param("now") Instant now);

    /** Moves every still-valid ticket of a booking to the given terminal status (refund/cancel). */
    @Modifying(flushAutomatically = true)
    @Query("""
            update Ticket t set t.status = :status, t.version = t.version + 1
             where t.booking.id = :bookingId and t.status = com.eventsphere.entity.enums.TicketStatus.VALID
            """)
    int invalidateValidTickets(@Param("bookingId") UUID bookingId, @Param("status") TicketStatus status);
}
