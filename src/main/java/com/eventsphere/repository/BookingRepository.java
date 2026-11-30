package com.eventsphere.repository;

import com.eventsphere.entity.Booking;
import com.eventsphere.entity.enums.BookingStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface BookingRepository extends JpaRepository<Booking, UUID>, JpaSpecificationExecutor<Booking> {

    @EntityGraph(attributePaths = {"items", "items.ticketCategory", "event", "event.organizer", "customer"})
    @Query("select b from Booking b where b.id = :id")
    Optional<Booking> findDetailedById(@Param("id") UUID id);

    /**
     * Pessimistic row lock on a booking. Payment confirmation, cancellation and the expiry job all
     * take this lock first, so these state transitions are serialised per booking.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select b from Booking b where b.id = :id")
    Optional<Booking> lockById(@Param("id") UUID id);

    @Query("""
            select b.id from Booking b
            where b.status = com.eventsphere.entity.enums.BookingStatus.PENDING and b.expiresAt <= :now
            order by b.expiresAt
            """)
    List<UUID> findExpiredPendingIds(@Param("now") Instant now, Pageable pageable);

    @Query("""
            select coalesce(sum(bi.quantity), 0) from BookingItem bi
            where bi.booking.customer.id = :customerId
              and bi.ticketCategory.id = :categoryId
              and bi.booking.status in :statuses
            """)
    long sumQuantityForCustomer(@Param("customerId") UUID customerId,
                                @Param("categoryId") UUID categoryId,
                                @Param("statuses") Collection<BookingStatus> statuses);

    @Query("select b.id from Booking b where b.event.id = :eventId and b.status in :statuses")
    List<UUID> findIdsByEventAndStatusIn(@Param("eventId") UUID eventId,
                                         @Param("statuses") Collection<BookingStatus> statuses);

    @Query("""
            select distinct b.customer.id from Booking b
            where b.event.id = :eventId and b.status = com.eventsphere.entity.enums.BookingStatus.CONFIRMED
            """)
    List<UUID> findConfirmedCustomerIds(@Param("eventId") UUID eventId);
}
