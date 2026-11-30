package com.eventsphere.repository;

import com.eventsphere.entity.TicketCategory;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.UUID;

public interface TicketCategoryRepository extends JpaRepository<TicketCategory, UUID> {

    List<TicketCategory> findByEvent_IdOrderByPriceAsc(UUID eventId);

    List<TicketCategory> findByEvent_IdAndActiveTrueOrderByPriceAsc(UUID eventId);

    boolean existsByEvent_IdAndNameIgnoreCase(UUID eventId, String name);

    @Query("select coalesce(sum(tc.totalQuantity), 0) from TicketCategory tc where tc.event.id = :eventId and tc.id <> :excludeId")
    long sumTotalQuantityExcluding(@Param("eventId") UUID eventId, @Param("excludeId") UUID excludeId);

    @Query("select coalesce(sum(tc.totalQuantity), 0) from TicketCategory tc where tc.event.id = :eventId")
    long sumTotalQuantity(@Param("eventId") UUID eventId);

    /**
     * Atomically reserves {@code qty} tickets. The WHERE clause makes the check-and-decrement a single
     * statement: PostgreSQL row-locks the category for the update, re-evaluates the predicate after any
     * concurrent writer commits, and returns 0 rows when there is not enough stock. Overselling is
     * therefore impossible; the CHECK constraint ck_tc_remaining is a second line of defence.
     *
     * @return 1 if reserved, 0 if insufficient stock or inactive
     */
    @Modifying(flushAutomatically = true)
    @Query("""
            update TicketCategory tc
               set tc.remainingQuantity = tc.remainingQuantity - :qty, tc.version = tc.version + 1
             where tc.id = :id and tc.active = true and tc.remainingQuantity >= :qty
            """)
    int reserve(@Param("id") UUID id, @Param("qty") int qty);

    /** Returns previously reserved tickets to inventory (never above the total). */
    @Modifying(flushAutomatically = true)
    @Query("""
            update TicketCategory tc
               set tc.remainingQuantity = tc.remainingQuantity + :qty, tc.version = tc.version + 1
             where tc.id = :id and tc.remainingQuantity + :qty <= tc.totalQuantity
            """)
    int release(@Param("id") UUID id, @Param("qty") int qty);

    /**
     * Changes total quantity while preserving the number already sold/reserved. Fails (0 rows) if the
     * new total would be lower than what has already been sold or reserved.
     */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("""
            update TicketCategory tc
               set tc.remainingQuantity = tc.remainingQuantity + (:newTotal - tc.totalQuantity),
                   tc.totalQuantity = :newTotal,
                   tc.version = tc.version + 1
             where tc.id = :id and tc.remainingQuantity + (:newTotal - tc.totalQuantity) >= 0
            """)
    int resizeTotal(@Param("id") UUID id, @Param("newTotal") int newTotal);
}
