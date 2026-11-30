package com.eventsphere.repository;

import com.eventsphere.entity.Refund;
import com.eventsphere.entity.enums.RefundStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.Optional;
import java.util.UUID;

public interface RefundRepository extends JpaRepository<Refund, UUID> {

    boolean existsByPayment_IdAndStatusNot(UUID paymentId, RefundStatus status);

    Optional<Refund> findFirstByPayment_IdAndStatusIn(UUID paymentId, Collection<RefundStatus> statuses);

    @Query("select r.booking.id from Refund r where r.id = :id")
    Optional<UUID> findBookingIdById(@Param("id") UUID id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select r from Refund r where r.id = :id")
    Optional<Refund> lockById(@Param("id") UUID id);

    @EntityGraph(attributePaths = {"booking", "booking.event", "booking.event.organizer", "payment"})
    @Query("select r from Refund r where r.id = :id")
    Optional<Refund> findDetailedById(@Param("id") UUID id);

    @EntityGraph(attributePaths = {"booking", "payment"})
    Page<Refund> findByBooking_Customer_Id(UUID customerId, Pageable pageable);

    @EntityGraph(attributePaths = {"booking", "payment"})
    Page<Refund> findByBooking_Event_Organizer_Id(UUID organizerId, Pageable pageable);

    @EntityGraph(attributePaths = {"booking", "payment"})
    Page<Refund> findByStatus(RefundStatus status, Pageable pageable);

    @EntityGraph(attributePaths = {"booking", "payment"})
    Page<Refund> findAllBy(Pageable pageable);
}
