package com.eventsphere.unit;

import com.eventsphere.dto.payment.PaymentResponse;
import com.eventsphere.entity.Booking;
import com.eventsphere.entity.Event;
import com.eventsphere.entity.Payment;
import com.eventsphere.entity.TicketCategory;
import com.eventsphere.entity.User;
import com.eventsphere.entity.enums.BookingStatus;
import com.eventsphere.entity.enums.PaymentStatus;
import com.eventsphere.entity.enums.RoleName;
import com.eventsphere.exception.ApiException;
import com.eventsphere.exception.BadRequestException;
import com.eventsphere.exception.ConflictException;
import com.eventsphere.notification.NotificationPublisher;
import com.eventsphere.repository.BookingRepository;
import com.eventsphere.repository.PaymentRepository;
import com.eventsphere.security.AppUserPrincipal;
import com.eventsphere.service.AuditService;
import com.eventsphere.service.BookingLifecycle;
import com.eventsphere.service.EventAccessPolicy;
import com.eventsphere.service.PaymentService;
import com.eventsphere.service.TicketIssuanceService;
import com.eventsphere.service.payment.SimulatedPaymentGateway;
import com.eventsphere.support.Fixtures;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class PaymentServiceTest {

    private final Instant now = Instant.parse("2026-06-01T12:00:00Z");
    private PaymentRepository payments;
    private BookingRepository bookings;
    private BookingLifecycle lifecycle;
    private TicketIssuanceService issuance;
    private PaymentService service;

    private User customer;
    private AppUserPrincipal actor;
    private Booking booking;
    private Payment payment;

    @BeforeEach
    void setUp() {
        payments = mock(PaymentRepository.class);
        bookings = mock(BookingRepository.class);
        lifecycle = mock(BookingLifecycle.class);
        issuance = mock(TicketIssuanceService.class);
        service = new PaymentService(payments, bookings, new SimulatedPaymentGateway(), lifecycle, issuance,
                mock(EventAccessPolicy.class), mock(AuditService.class), mock(NotificationPublisher.class),
                Clock.fixed(now, ZoneOffset.UTC));

        customer = Fixtures.user("customer@test.dev");
        actor = Fixtures.principal(customer, RoleName.CUSTOMER);
        Event event = Fixtures.publishedEvent(now);
        TicketCategory category = Fixtures.category(event, "GA", "25.00", 100, 4, now);
        booking = Fixtures.pendingBooking(customer, event, category, 2, now.plus(Duration.ofMinutes(10)));
        payment = Fixtures.pendingPayment(booking, "key-12345678");

        when(payments.findBookingIdById(payment.getId())).thenReturn(Optional.of(booking.getId()));
        when(bookings.lockById(booking.getId())).thenReturn(Optional.of(booking));
        when(payments.lockById(payment.getId())).thenReturn(Optional.of(payment));
        when(issuance.issue(any(), any())).thenReturn(List.of());
    }

    @Test
    @DisplayName("replaying an Idempotency-Key returns the original payment without creating another")
    void idempotentReplay() {
        when(payments.findByIdempotencyKey("key-12345678")).thenReturn(Optional.of(payment));
        PaymentService.InitiationResult result = service.initiate(booking.getId(), "key-12345678", actor);
        assertFalse(result.created());
        assertEquals(payment.getId(), result.payment().id());
        verify(payments, never()).save(any());
    }

    @Test
    @DisplayName("an Idempotency-Key reused for a different booking is rejected")
    void idempotencyKeyReuseRejected() {
        when(payments.findByIdempotencyKey("key-12345678")).thenReturn(Optional.of(payment));
        ApiException ex = assertThrows(ConflictException.class,
                () -> service.initiate(UUID.randomUUID(), "key-12345678", actor));
        assertEquals("IDEMPOTENCY_KEY_REUSED", ex.getCode());
    }

    @Test
    void malformedIdempotencyKeyRejected() {
        assertThrows(BadRequestException.class, () -> service.initiate(booking.getId(), "short", actor));
        assertThrows(BadRequestException.class, () -> service.initiate(booking.getId(), "bad key with spaces", actor));
    }

    @Test
    @DisplayName("successful payment confirms the booking and issues tickets once")
    void successConfirmsBooking() {
        PaymentResponse response = service.simulateSuccess(payment.getId(), actor);
        assertEquals(PaymentStatus.SUCCESS, response.status());
        assertEquals(BookingStatus.CONFIRMED, booking.getStatus());
        verify(issuance).issue(booking, now);
    }

    @Test
    @DisplayName("a repeated success call is a no-op: no second ticket issuance")
    void duplicateSuccessIsIdempotent() {
        service.simulateSuccess(payment.getId(), actor);
        PaymentResponse again = service.simulateSuccess(payment.getId(), actor);
        assertEquals(PaymentStatus.SUCCESS, again.status());
        verify(issuance, org.mockito.Mockito.times(1)).issue(any(), any());
    }

    @Test
    @DisplayName("paying after the reservation expired fails the payment and expires the booking")
    void paymentAfterExpiryFails() {
        Booking expired = Fixtures.pendingBooking(customer, booking.getEvent(), booking.getItems().get(0).getTicketCategory(),
                1, now.minusSeconds(1));
        Payment late = Fixtures.pendingPayment(expired, "key-late-0001");
        when(payments.findBookingIdById(late.getId())).thenReturn(Optional.of(expired.getId()));
        when(bookings.lockById(expired.getId())).thenReturn(Optional.of(expired));
        when(payments.lockById(late.getId())).thenReturn(Optional.of(late));

        PaymentResponse response = service.simulateSuccess(late.getId(), actor);

        assertEquals(PaymentStatus.FAILED, response.status());
        assertEquals("Reservation expired", response.failureReason());
        verify(lifecycle).expirePending(expired, now);
        verify(issuance, never()).issue(any(), any());
    }

    @Test
    @DisplayName("a failed payment cannot later be marked successful")
    void failedPaymentCannotSucceed() {
        service.simulateFailure(payment.getId(), "Card declined", actor);
        ApiException ex = assertThrows(ConflictException.class, () -> service.simulateSuccess(payment.getId(), actor));
        assertEquals("PAYMENT_NOT_PENDING", ex.getCode());
        assertEquals(BookingStatus.PENDING, booking.getStatus());
    }

    @Test
    @DisplayName("another customer cannot confirm someone else's payment")
    void otherCustomerCannotPay() {
        AppUserPrincipal stranger = Fixtures.principal(Fixtures.user("other@test.dev"), RoleName.CUSTOMER);
        assertThrows(com.eventsphere.exception.NotFoundException.class,
                () -> service.simulateSuccess(payment.getId(), stranger));
        assertEquals(PaymentStatus.PENDING, payment.getStatus());
    }
}
