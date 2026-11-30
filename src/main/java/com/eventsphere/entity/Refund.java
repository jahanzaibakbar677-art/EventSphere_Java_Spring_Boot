package com.eventsphere.entity;

import com.eventsphere.entity.enums.RefundStatus;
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

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "refunds")
public class Refund {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "payment_id", nullable = false)
    private Payment payment;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "booking_id", nullable = false)
    private Booking booking;

    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal amount;

    @Column(nullable = false, length = 500)
    private String reason;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private RefundStatus status = RefundStatus.REQUESTED;

    @Column(name = "requested_by", nullable = false)
    private UUID requestedBy;

    @Column(name = "decided_by")
    private UUID decidedBy;

    @Column(name = "decision_note", length = 500)
    private String decisionNote;

    @Column(name = "requested_at", nullable = false)
    private Instant requestedAt;

    @Column(name = "decided_at")
    private Instant decidedAt;

    @Column(name = "processed_at")
    private Instant processedAt;

    @Version
    private Long version;

    protected Refund() {
    }

    public Refund(Payment payment, String reason, UUID requestedBy, Instant requestedAt) {
        this.payment = payment;
        this.booking = payment.getBooking();
        this.amount = payment.getAmount();
        this.reason = reason;
        this.requestedBy = requestedBy;
        this.requestedAt = requestedAt;
    }

    public void approve(UUID actor, String note, Instant now) {
        this.status = RefundStatus.APPROVED;
        this.decidedBy = actor;
        this.decisionNote = note;
        this.decidedAt = now;
    }

    public void reject(UUID actor, String note, Instant now) {
        this.status = RefundStatus.REJECTED;
        this.decidedBy = actor;
        this.decisionNote = note;
        this.decidedAt = now;
    }

    public void markProcessed(Instant now) {
        this.status = RefundStatus.PROCESSED;
        this.processedAt = now;
    }

    public UUID getId() { return id; }
    public Payment getPayment() { return payment; }
    public Booking getBooking() { return booking; }
    public BigDecimal getAmount() { return amount; }
    public String getReason() { return reason; }
    public RefundStatus getStatus() { return status; }
    public UUID getRequestedBy() { return requestedBy; }
    public UUID getDecidedBy() { return decidedBy; }
    public String getDecisionNote() { return decisionNote; }
    public Instant getRequestedAt() { return requestedAt; }
    public Instant getDecidedAt() { return decidedAt; }
    public Instant getProcessedAt() { return processedAt; }
}
