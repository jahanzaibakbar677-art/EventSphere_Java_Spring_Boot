package com.eventsphere.unit;

import com.eventsphere.dto.booking.CreateBookingRequest;
import com.eventsphere.entity.Event;
import com.eventsphere.entity.TicketCategory;
import com.eventsphere.entity.User;
import com.eventsphere.entity.enums.EventStatus;
import com.eventsphere.entity.enums.RoleName;
import com.eventsphere.exception.ApiException;
import com.eventsphere.exception.BadRequestException;
import com.eventsphere.exception.BusinessRuleException;
import com.eventsphere.exception.NotFoundException;
import com.eventsphere.notification.NotificationPublisher;
import com.eventsphere.repository.BookingRepository;
import com.eventsphere.repository.EventRepository;
import com.eventsphere.repository.TicketCategoryRepository;
import com.eventsphere.repository.UserRepository;
import com.eventsphere.security.AppUserPrincipal;
import com.eventsphere.service.AuditService;
import com.eventsphere.service.BookingLifecycle;
import com.eventsphere.service.BookingService;
import com.eventsphere.service.EventAccessPolicy;
import com.eventsphere.service.InventoryService;
import com.eventsphere.support.Fixtures;
import com.eventsphere.support.TestProperties;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.SortedMap;
import java.util.TreeMap;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class BookingServiceTest {

    private final Instant now = Instant.parse("2026-06-01T12:00:00Z");
    private EventRepository events;
    private TicketCategoryRepository categories;
    private BookingRepository bookings;
    private InventoryService inventory;
    private BookingService service;
    private User customer;
    private AppUserPrincipal actor;
    private Event event;
    private TicketCategory vip;
    private TicketCategory standard;

    @BeforeEach
    void setUp() {
        events = mock(EventRepository.class);
        categories = mock(TicketCategoryRepository.class);
        bookings = mock(BookingRepository.class);
        inventory = mock(InventoryService.class);
        UserRepository users = mock(UserRepository.class);
        service = new BookingService(bookings, events, categories, users, inventory, mock(BookingLifecycle.class),
                mock(EventAccessPolicy.class), mock(AuditService.class), mock(NotificationPublisher.class),
                TestProperties.defaults(), Clock.fixed(now, ZoneOffset.UTC));

        customer = Fixtures.user("buyer@test.dev");
        actor = Fixtures.principal(customer, RoleName.CUSTOMER);
        event = Fixtures.publishedEvent(now);
        vip = Fixtures.category(event, "VIP", "150.00", 10, 2, now);
        standard = Fixtures.category(event, "Standard", "50.00", 100, 6, now);

        when(events.lockForBookingById(event.getId())).thenReturn(Optional.of(event));
        when(users.lockById(customer.getId())).thenReturn(Optional.of(customer));
        when(categories.findAllById(any())).thenReturn(List.of(vip, standard));
        when(bookings.sumQuantityForCustomer(any(), any(), anyCollection())).thenReturn(0L);
        when(bookings.save(any())).thenAnswer(inv -> inv.getArgument(0));
    }

    private CreateBookingRequest request(CreateBookingRequest.Item... items) {
        return new CreateBookingRequest(event.getId(), List.of(items));
    }

    @Test
    void createsPendingBookingAndReservesMergedQuantitiesInIdOrder() {
        var response = service.create(actor, request(
                new CreateBookingRequest.Item(standard.getId(), 2),
                new CreateBookingRequest.Item(vip.getId(), 1),
                new CreateBookingRequest.Item(standard.getId(), 1)));

        SortedMap<UUID, Integer> expected = new TreeMap<>(Map.of(standard.getId(), 3, vip.getId(), 1));
        verify(inventory).reserve(eq(expected), any());
        assertEquals(new java.math.BigDecimal("300.00"), response.totalAmount());
        assertEquals(now.plusSeconds(15 * 60), response.expiresAt());
    }

    @Test
    void enforcesMaximumTicketsPerCustomerIncludingExistingBookings() {
        when(bookings.sumQuantityForCustomer(eq(customer.getId()), eq(vip.getId()), anyCollection())).thenReturn(1L);
        ApiException ex = assertThrows(BusinessRuleException.class,
                () -> service.create(actor, request(new CreateBookingRequest.Item(vip.getId(), 2))));
        assertEquals("PURCHASE_LIMIT_EXCEEDED", ex.getCode());
        verify(inventory, never()).reserve(any(), any());
    }

    @Test
    void rejectsSalesOutsideTheSalesWindow() {
        vip.setSalesEndsAt(now.minusSeconds(1));
        ApiException ex = assertThrows(BusinessRuleException.class,
                () -> service.create(actor, request(new CreateBookingRequest.Item(vip.getId(), 1))));
        assertEquals("SALES_CLOSED", ex.getCode());
    }

    @Test
    void rejectsCategoriesOfAnotherEvent() {
        TicketCategory foreign = Fixtures.category(Fixtures.publishedEvent(now), "GA", "10.00", 10, 2, now);
        when(categories.findAllById(any())).thenReturn(List.of(foreign));
        assertThrows(BadRequestException.class,
                () -> service.create(actor, request(new CreateBookingRequest.Item(foreign.getId(), 1))));
    }

    @Test
    void rejectsCancelledAndUnpublishedEvents() {
        event.setStatus(EventStatus.CANCELLED);
        ApiException cancelled = assertThrows(BusinessRuleException.class,
                () -> service.create(actor, request(new CreateBookingRequest.Item(vip.getId(), 1))));
        assertEquals("EVENT_CANCELLED", cancelled.getCode());

        event.setStatus(EventStatus.SCHEDULED);
        event.setPublicationStatus(com.eventsphere.entity.enums.PublicationStatus.UNPUBLISHED);
        assertThrows(NotFoundException.class,
                () -> service.create(actor, request(new CreateBookingRequest.Item(vip.getId(), 1))));
    }

    @Test
    void rejectsBookingsOutsideTheBookingWindow() {
        event.setBookingClosesAt(now.minusSeconds(1));
        ApiException ex = assertThrows(BusinessRuleException.class,
                () -> service.create(actor, request(new CreateBookingRequest.Item(vip.getId(), 1))));
        assertEquals("BOOKING_CLOSED", ex.getCode());
    }
}
