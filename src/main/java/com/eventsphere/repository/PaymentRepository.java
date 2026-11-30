package com.eventsphere.repository;

import com.eventsphere.entity.Payment;
import com.eventsphere.entity.enums.PaymentStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;
import java.util.UUID;

public interface PaymentRepository extends JpaRepository<Payment, UUID> {

    @EntityGraph(attributePaths = {"booking", "booking.customer", "booking.event", "booking.event.organizer"})
    Optional<Payment> findByIdempotencyKey(String idempotencyKey);

    Optional<Payment> findFirstByBooking_IdAndStatus(UUID bookingId, PaymentStatus status);

    @Query("select p.booking.id from Payment p where p.id = :id")
    Optional<UUID> findBookingIdById(@Param("id") UUID id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from Payment p where p.id = :id")
    Optional<Payment> lockById(@Param("id") UUID id);

    @EntityGraph(attributePaths = {"booking", "booking.customer", "booking.event", "booking.event.organizer"})
    @Query("select p from Payment p where p.id = :id")
    Optional<Payment> findDetailedById(@Param("id") UUID id);

    @EntityGraph(attributePaths = {"booking"})
    Page<Payment> findByBooking_Customer_Id(UUID customerId, Pageable pageable);

    @EntityGraph(attributePaths = {"booking"})
    Page<Payment> findByBooking_Event_Organizer_Id(UUID organizerId, Pageable pageable);

    @EntityGraph(attributePaths = {"booking"})
    Page<Payment> findAllBy(Pageable pageable);
}
