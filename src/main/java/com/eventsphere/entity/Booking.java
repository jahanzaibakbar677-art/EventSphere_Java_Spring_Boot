package com.eventsphere.entity;

import com.eventsphere.entity.enums.BookingStatus;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Entity
@Table(name = "bookings")
public class Booking {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(nullable = false, unique = true, length = 20)
    private String reference;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "customer_id", nullable = false)
    private User customer;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "event_id", nullable = false)
    private Event event;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private BookingStatus status = BookingStatus.PENDING;

    @Column(name = "total_amount", nullable = false, precision = 12, scale = 2)
    private BigDecimal totalAmount = BigDecimal.ZERO;

    @Column(nullable = false, length = 3)
    private String currency;

    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;

    @Column(name = "confirmed_at")
    private Instant confirmedAt;

    @Column(name = "cancelled_at")
    private Instant cancelledAt;

    @Column(name = "cancellation_reason", length = 500)
    private String cancellationReason;

    @OneToMany(mappedBy = "booking", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<BookingItem> items = new ArrayList<>();

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Version
    private Long version;

    protected Booking() {
    }

    public Booking(String reference, User customer, Event event, String currency, Instant expiresAt) {
        this.reference = reference;
        this.customer = customer;
        this.event = event;
        this.currency = currency;
        this.expiresAt = expiresAt;
    }

    public void addItem(TicketCategory category, int quantity) {
        BookingItem item = new BookingItem(this, category, quantity, category.getPrice());
        items.add(item);
        totalAmount = totalAmount.add(item.getLineTotal());
    }

    public int totalTickets() {
        return items.stream().mapToInt(BookingItem::getQuantity).sum();
    }

    public boolean isPending() {
        return status == BookingStatus.PENDING;
    }

    public boolean isReservationExpired(Instant now) {
        return status == BookingStatus.PENDING && !expiresAt.isAfter(now);
    }

    public void confirm(Instant now) {
        this.status = BookingStatus.CONFIRMED;
        this.confirmedAt = now;
    }

    public void cancel(Instant now, String reason) {
        this.status = BookingStatus.CANCELLED;
        this.cancelledAt = now;
        this.cancellationReason = reason;
    }

    public void expire(Instant now) {
        this.status = BookingStatus.EXPIRED;
        this.cancelledAt = now;
        this.cancellationReason = "Reservation expired before payment";
    }

    public void markRefunded() {
        this.status = BookingStatus.REFUNDED;
    }

    public UUID getId() { return id; }
    public String getReference() { return reference; }
    public User getCustomer() { return customer; }
    public Event getEvent() { return event; }
    public BookingStatus getStatus() { return status; }
    public BigDecimal getTotalAmount() { return totalAmount; }
    public String getCurrency() { return currency; }
    public Instant getExpiresAt() { return expiresAt; }
    public Instant getConfirmedAt() { return confirmedAt; }
    public Instant getCancelledAt() { return cancelledAt; }
    public String getCancellationReason() { return cancellationReason; }
    public List<BookingItem> getItems() { return items; }
    public Instant getCreatedAt() { return createdAt; }
}
