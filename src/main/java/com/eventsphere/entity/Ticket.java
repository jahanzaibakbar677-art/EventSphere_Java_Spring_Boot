package com.eventsphere.entity;

import com.eventsphere.entity.enums.TicketStatus;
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
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import java.time.Instant;
import java.util.UUID;

/** One admission ticket. Its verification token is derived (HMAC) from the id and never stored. */
@Entity
@Table(name = "tickets")
public class Ticket {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "ticket_code", nullable = false, unique = true, length = 20)
    private String ticketCode;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "booking_id", nullable = false)
    private Booking booking;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "booking_item_id", nullable = false)
    private BookingItem bookingItem;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "customer_id", nullable = false)
    private User customer;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "event_id", nullable = false)
    private Event event;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "ticket_category_id", nullable = false)
    private TicketCategory ticketCategory;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private TicketStatus status = TicketStatus.VALID;

    @Column(name = "issued_at", nullable = false)
    private Instant issuedAt;

    @Column(name = "checked_in_at")
    private Instant checkedInAt;

    @Column(name = "checked_in_by")
    private UUID checkedInBy;

    @Version
    private Long version;

    protected Ticket() {
    }

    public Ticket(String ticketCode, BookingItem item, Instant issuedAt) {
        this.ticketCode = ticketCode;
        this.bookingItem = item;
        this.booking = item.getBooking();
        this.customer = item.getBooking().getCustomer();
        this.event = item.getBooking().getEvent();
        this.ticketCategory = item.getTicketCategory();
        this.issuedAt = issuedAt;
    }

    public UUID getId() { return id; }
    public String getTicketCode() { return ticketCode; }
    public Booking getBooking() { return booking; }
    public BookingItem getBookingItem() { return bookingItem; }
    public User getCustomer() { return customer; }
    public Event getEvent() { return event; }
    public TicketCategory getTicketCategory() { return ticketCategory; }
    public TicketStatus getStatus() { return status; }
    public Instant getIssuedAt() { return issuedAt; }
    public Instant getCheckedInAt() { return checkedInAt; }
    public UUID getCheckedInBy() { return checkedInBy; }
}
