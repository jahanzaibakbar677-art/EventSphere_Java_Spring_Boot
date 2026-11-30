package com.eventsphere.unit;

import com.eventsphere.entity.Booking;
import com.eventsphere.entity.Event;
import com.eventsphere.entity.Payment;
import com.eventsphere.entity.Refund;
import com.eventsphere.entity.User;
import com.eventsphere.entity.enums.PaymentStatus;
import com.eventsphere.entity.enums.RefundStatus;
import com.eventsphere.entity.enums.RoleName;
import com.eventsphere.entity.enums.TicketStatus;
import com.eventsphere.exception.ApiException;
import com.eventsphere.exception.BusinessRuleException;
import com.eventsphere.exception.ConflictException;
import com.eventsphere.notification.NotificationPublisher;
import com.eventsphere.repository.BookingRepository;
import com.eventsphere.repository.PaymentRepository;
import com.eventsphere.repository.RefundRepository;
import com.eventsphere.repository.TicketRepository;
import com.eventsphere.security.AppUserPrincipal;
import com.eventsphere.service.AuditService;
import com.eventsphere.service.EventAccessPolicy;
import com.eventsphere.service.InventoryService;
import com.eventsphere.service.RefundService;
import com.eventsphere.service.payment.SimulatedPaymentGateway;
import com.eventsphere.support.Fixtures;
import com.eventsphere.support.TestEntities;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class RefundServiceTest {

    private final Instant now = Instant.parse("2026-06-01T12:00:00Z");
    private RefundRepository refunds;
    private PaymentRepository payments;
    private TicketRepository tickets;
    private EventAccessPolicy policy;
    private RefundService service;
    private AppUserPrincipal actor;
    private Booking booking;
    private Payment payment;

    @BeforeEach
    void setUp() {
        refunds = mock(RefundRepository.class);
        payments = mock(PaymentRepository.class);
        tickets = mock(TicketRepository.class);
        policy = mock(EventAccessPolicy.class);
        BookingRepository bookings = mock(BookingRepository.class);
        service = new RefundService(refunds, bookings, payments, tickets, mock(InventoryService.class),
                new SimulatedPaymentGateway(), policy, mock(AuditService.class), mock(NotificationPublisher.class),
                Clock.fixed(now, ZoneOffset.UTC));

        User customer = Fixtures.user("refund@test.dev");
        actor = Fixtures.principal(customer, RoleName.CUSTOMER);
        Event event = Fixtures.publishedEvent(now);
        booking = Fixtures.pendingBooking(customer, event, Fixtures.category(event, "GA", "40.00", 10, 4, now), 2, now.plusSeconds(60));
        booking.confirm(now);
        payment = Fixtures.pendingPayment(booking, "refund-key-1");
        payment.markSucceeded("SIM-1", now);

        when(bookings.lockById(booking.getId())).thenReturn(Optional.of(booking));
        when(payments.findFirstByBooking_IdAndStatus(booking.getId(), PaymentStatus.SUCCESS)).thenReturn(Optional.of(payment));
        when(refunds.save(any())).thenAnswer(inv -> TestEntities.withId(inv.getArgument(0), UUID.randomUUID()));
    }

    @Test
    void customerCanRequestRefundForConfirmedBooking() {
        var response = service.request(booking.getId(), "Cannot attend", actor);
        assertEquals(RefundStatus.REQUESTED, response.status());
        assertEquals(new java.math.BigDecimal("80.00"), response.amount());
    }

    @Test
    void duplicateRefundRequestsAreRejected() {
        when(refunds.existsByPayment_IdAndStatusNot(payment.getId(), RefundStatus.REJECTED)).thenReturn(true);
        ApiException ex = assertThrows(ConflictException.class, () -> service.request(booking.getId(), "again", actor));
        assertEquals("REFUND_ALREADY_EXISTS", ex.getCode());
        verify(refunds, never()).save(any());
    }

    @Test
    void bookingsWithUsedTicketsCannotBeRefunded() {
        when(tickets.countByBooking_IdAndStatus(booking.getId(), TicketStatus.USED)).thenReturn(1L);
        ApiException ex = assertThrows(BusinessRuleException.class, () -> service.request(booking.getId(), "late", actor));
        assertEquals("TICKET_ALREADY_USED", ex.getCode());
    }

    @Test
    void onlyRequestedRefundsCanBeApprovedOrRejected() {
        Refund refund = TestEntities.withId(new Refund(payment, "reason", actor.getId(), now), UUID.randomUUID());
        refund.reject(UUID.randomUUID(), "no", now);
        when(refunds.lockById(refund.getId())).thenReturn(Optional.of(refund));
        when(policy.canManage(any(), any())).thenReturn(true);
        ApiException ex = assertThrows(ConflictException.class, () -> service.approve(refund.getId(), "ok", actor));
        assertEquals("INVALID_REFUND_STATE", ex.getCode());
    }
}
