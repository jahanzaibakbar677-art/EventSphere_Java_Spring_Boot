package com.eventsphere.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/**
 * A priced allocation of tickets for an event. {@code remainingQuantity} is only ever changed
 * through atomic conditional UPDATE statements (see TicketCategoryRepository) so that concurrent
 * reservations can never oversell.
 */
@Entity
@Table(name = "ticket_categories")
public class TicketCategory {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "event_id", nullable = false)
    private Event event;

    @Column(nullable = false, length = 80)
    private String name;

    @Column(length = 500)
    private String description;

    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal price;

    @Column(name = "total_quantity", nullable = false)
    private int totalQuantity;

    @Column(name = "remaining_quantity", nullable = false)
    private int remainingQuantity;

    @Column(name = "max_per_customer", nullable = false)
    private int maxPerCustomer;

    @Column(name = "sales_starts_at", nullable = false)
    private Instant salesStartsAt;

    @Column(name = "sales_ends_at", nullable = false)
    private Instant salesEndsAt;

    @Column(nullable = false)
    private boolean active = true;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Version
    private Long version;

    protected TicketCategory() {
    }

    public TicketCategory(Event event, String name, BigDecimal price, int totalQuantity, int maxPerCustomer,
                          Instant salesStartsAt, Instant salesEndsAt) {
        this.event = event;
        this.name = name;
        this.price = price;
        this.totalQuantity = totalQuantity;
        this.remainingQuantity = totalQuantity;
        this.maxPerCustomer = maxPerCustomer;
        this.salesStartsAt = salesStartsAt;
        this.salesEndsAt = salesEndsAt;
    }

    public boolean isOnSale(Instant now) {
        return active && !now.isBefore(salesStartsAt) && now.isBefore(salesEndsAt);
    }

    public int getSoldOrReservedQuantity() {
        return totalQuantity - remainingQuantity;
    }

    public UUID getId() { return id; }
    public Event getEvent() { return event; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    public BigDecimal getPrice() { return price; }
    public void setPrice(BigDecimal price) { this.price = price; }
    public int getTotalQuantity() { return totalQuantity; }
    public int getRemainingQuantity() { return remainingQuantity; }
    public int getMaxPerCustomer() { return maxPerCustomer; }
    public void setMaxPerCustomer(int maxPerCustomer) { this.maxPerCustomer = maxPerCustomer; }
    public Instant getSalesStartsAt() { return salesStartsAt; }
    public void setSalesStartsAt(Instant salesStartsAt) { this.salesStartsAt = salesStartsAt; }
    public Instant getSalesEndsAt() { return salesEndsAt; }
    public void setSalesEndsAt(Instant salesEndsAt) { this.salesEndsAt = salesEndsAt; }
    public boolean isActive() { return active; }
    public void setActive(boolean active) { this.active = active; }
    public Long getVersion() { return version; }
    public Instant getCreatedAt() { return createdAt; }
}
