package com.eventsphere.service;

import com.eventsphere.entity.Booking;
import com.eventsphere.entity.BookingItem;
import com.eventsphere.exception.BusinessRuleException;
import com.eventsphere.repository.TicketCategoryRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.Comparator;
import java.util.Map;
import java.util.SortedMap;
import java.util.UUID;

/**
 * The only component that changes ticket inventory. All changes are single atomic UPDATE statements
 * executed inside the caller's transaction (propagation MANDATORY), always in ascending category-id
 * order so two multi-category bookings can never deadlock each other.
 */
@Service
public class InventoryService {

    private static final Logger log = LoggerFactory.getLogger(InventoryService.class);

    private final TicketCategoryRepository repository;

    public InventoryService(TicketCategoryRepository repository) {
        this.repository = repository;
    }

    /**
     * @param quantities category id -> quantity, sorted by id
     * @throws BusinessRuleException SOLD_OUT if any category lacks stock (the caller's transaction rolls
     *                               back, undoing reservations already made for other categories)
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public void reserve(SortedMap<UUID, Integer> quantities, Map<UUID, String> namesForErrors) {
        quantities.forEach((categoryId, qty) -> {
            if (repository.reserve(categoryId, qty) == 0) {
                throw new BusinessRuleException("INSUFFICIENT_INVENTORY",
                        "Not enough tickets remaining for '" + namesForErrors.getOrDefault(categoryId, categoryId.toString()) + "'.");
            }
        });
    }

    /** Returns a booking's reserved tickets to inventory. */
    @Transactional(propagation = Propagation.MANDATORY)
    public void release(Booking booking) {
        booking.getItems().stream()
                .sorted(Comparator.comparing((BookingItem i) -> i.getTicketCategory().getId()))
                .forEach(item -> {
                    UUID categoryId = item.getTicketCategory().getId();
                    if (repository.release(categoryId, item.getQuantity()) == 0) {
                        log.error("Inventory release rejected for category {} (booking {}): would exceed total",
                                categoryId, booking.getId());
                        throw new IllegalStateException("Inventory inconsistency for category " + categoryId);
                    }
                });
    }
}
