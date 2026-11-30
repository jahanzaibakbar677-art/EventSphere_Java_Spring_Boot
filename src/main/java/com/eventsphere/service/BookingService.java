package com.eventsphere.service;

import com.eventsphere.config.AppProperties;
import com.eventsphere.dto.booking.BookingResponse;
import com.eventsphere.dto.booking.CreateBookingRequest;
import com.eventsphere.dto.common.PageResponse;
import com.eventsphere.entity.Booking;
import com.eventsphere.entity.Event;
import com.eventsphere.entity.TicketCategory;
import com.eventsphere.entity.User;
import com.eventsphere.entity.enums.BookingStatus;
import com.eventsphere.entity.enums.NotificationType;
import com.eventsphere.exception.BadRequestException;
import com.eventsphere.exception.BusinessRuleException;
import com.eventsphere.exception.ConflictException;
import com.eventsphere.exception.NotFoundException;
import com.eventsphere.mapper.BookingMapper;
import com.eventsphere.notification.NotificationPublisher;
import com.eventsphere.repository.BookingRepository;
import com.eventsphere.repository.EventRepository;
import com.eventsphere.repository.TicketCategoryRepository;
import com.eventsphere.repository.UserRepository;
import com.eventsphere.security.AppUserPrincipal;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.Map;
import java.util.SortedMap;
import java.util.TreeMap;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Reservation workflow. Creating a booking validates the event, categories, sales windows and
 * per-customer limits, then atomically reserves inventory and stores a PENDING booking that expires
 * if it is not paid within the reservation TTL.
 */
@Service
public class BookingService {

    private static final EnumSet<BookingStatus> HOLDING_STATUSES = EnumSet.of(BookingStatus.PENDING, BookingStatus.CONFIRMED);

    private final BookingRepository bookingRepository;
    private final EventRepository eventRepository;
    private final TicketCategoryRepository ticketCategoryRepository;
    private final UserRepository userRepository;
    private final InventoryService inventoryService;
    private final BookingLifecycle lifecycle;
    private final EventAccessPolicy accessPolicy;
    private final AuditService auditService;
    private final NotificationPublisher notifications;
    private final Duration reservationTtl;
    private final Clock clock;

    public BookingService(BookingRepository bookingRepository, EventRepository eventRepository,
                          TicketCategoryRepository ticketCategoryRepository, UserRepository userRepository,
                          InventoryService inventoryService, BookingLifecycle lifecycle,
                          EventAccessPolicy accessPolicy, AuditService auditService,
                          NotificationPublisher notifications, AppProperties properties, Clock clock) {
        this.bookingRepository = bookingRepository;
        this.eventRepository = eventRepository;
        this.ticketCategoryRepository = ticketCategoryRepository;
        this.userRepository = userRepository;
        this.inventoryService = inventoryService;
        this.lifecycle = lifecycle;
        this.accessPolicy = accessPolicy;
        this.auditService = auditService;
        this.notifications = notifications;
        this.reservationTtl = properties.booking().reservationTtl();
        this.clock = clock;
    }

    @Transactional
    public BookingResponse create(AppUserPrincipal actor, CreateBookingRequest request) {
        Instant now = clock.instant();

        // 1. merge duplicate lines and order by id (deterministic lock order)
        SortedMap<UUID, Integer> quantities = new TreeMap<>();
        request.items().forEach(i -> quantities.merge(i.ticketCategoryId(), i.quantity(), Integer::sum));

        // 2. validate the event (shared lock: serialises against concurrent cancellation/unpublishing)
        Event event = eventRepository.lockForBookingById(request.eventId())
                .filter(Event::isPubliclyVisible)
                .orElseThrow(() -> new NotFoundException("Event", request.eventId()));
        if (event.isCancelled()) {
            throw new BusinessRuleException("EVENT_CANCELLED", "This event has been cancelled.");
        }
        if (!event.isBookable(now)) {
            throw new BusinessRuleException("BOOKING_CLOSED", "Bookings are not open for this event.");
        }

        // 3. serialise concurrent bookings by the same customer (per-customer limit check below)
        User customer = userRepository.lockById(actor.getId())
                .orElseThrow(() -> new NotFoundException("User", actor.getId()));

        // 4. validate ticket categories, sales windows and purchase limits
        Map<UUID, TicketCategory> categories = ticketCategoryRepository.findAllById(quantities.keySet()).stream()
                .collect(Collectors.toMap(TicketCategory::getId, Function.identity()));
        Map<UUID, String> names = new HashMap<>();
        for (Map.Entry<UUID, Integer> line : quantities.entrySet()) {
            TicketCategory category = categories.get(line.getKey());
            if (category == null || !category.getEvent().getId().equals(event.getId())) {
                throw new BadRequestException("INVALID_TICKET_CATEGORY",
                        "Ticket category " + line.getKey() + " does not belong to this event.");
            }
            names.put(category.getId(), category.getName());
            if (!category.isOnSale(now)) {
                throw new BusinessRuleException("SALES_CLOSED", "'" + category.getName() + "' is not on sale.");
            }
            long alreadyHeld = bookingRepository.sumQuantityForCustomer(customer.getId(), category.getId(), HOLDING_STATUSES);
            if (alreadyHeld + line.getValue() > category.getMaxPerCustomer()) {
                throw new BusinessRuleException("PURCHASE_LIMIT_EXCEEDED",
                        "You can hold at most " + category.getMaxPerCustomer() + " '" + category.getName()
                                + "' tickets (already holding " + alreadyHeld + ").");
            }
        }

        // 5. atomically reserve inventory (throws and rolls everything back if any line is short)
        inventoryService.reserve(quantities, names);

        // 6. create the pending booking with an expiry deadline
        Booking booking = new Booking(ReferenceGenerator.booking(), customer, event, event.getCurrency(),
                now.plus(reservationTtl));
        quantities.forEach((id, qty) -> booking.addItem(categories.get(id), qty));
        bookingRepository.save(booking);

        auditService.record(AuditActions.BOOKING_CREATED, "Booking", booking.getId(), "reference",
                booking.getReference(), "eventId", event.getId(), "tickets", booking.totalTickets(),
                "amount", booking.getTotalAmount());
        notifications.publish(customer.getId(), NotificationType.BOOKING_CREATED, "Reservation created",
                "Booking " + booking.getReference() + " for " + event.getTitle() + " is reserved until "
                        + booking.getExpiresAt() + ". Complete payment to confirm it.", booking.getId());
        return BookingMapper.toResponse(booking);
    }

    @Transactional(readOnly = true)
    public BookingResponse get(UUID bookingId, AppUserPrincipal actor) {
        Booking booking = bookingRepository.findDetailedById(bookingId)
                .orElseThrow(() -> new NotFoundException("Booking", bookingId));
        requireCanView(booking, actor);
        return BookingMapper.toResponse(booking);
    }

    /**
     * Customers see their own bookings. With {@code eventId}, organizers/admins see all bookings for an
     * event they manage. Admins without filters see every booking.
     */
    @Transactional(readOnly = true)
    public PageResponse<BookingResponse> list(AppUserPrincipal actor, UUID eventId, BookingStatus status, Pageable pageable) {
        Specification<Booking> spec = (r, q, cb) -> cb.conjunction();
        boolean managedView = false;
        if (eventId != null) {
            Event event = eventRepository.findById(eventId).orElseThrow(() -> new NotFoundException("Event", eventId));
            managedView = accessPolicy.canManage(event, actor);
            spec = spec.and((r, q, cb) -> cb.equal(r.get("event").get("id"), eventId));
        } else if (actor.isAdmin()) {
            managedView = true;
        }
        if (!managedView) {
            spec = spec.and((r, q, cb) -> cb.equal(r.get("customer").get("id"), actor.getId()));
        }
        if (status != null) {
            spec = spec.and((r, q, cb) -> cb.equal(r.get("status"), status));
        }
        return PageResponse.of(bookingRepository.findAll(spec, pageable), BookingMapper::toResponse);
    }

    /**
     * Cancels an unpaid reservation and releases its inventory. Confirmed (paid) bookings are cancelled
     * through the refund workflow so money and tickets stay consistent.
     */
    @Transactional
    public BookingResponse cancel(UUID bookingId, AppUserPrincipal actor, String reason) {
        Booking booking = bookingRepository.lockById(bookingId)
                .orElseThrow(() -> new NotFoundException("Booking", bookingId));
        boolean owner = booking.getCustomer().getId().equals(actor.getId());
        if (!owner && !actor.isAdmin()) {
            throw new NotFoundException("Booking", bookingId);
        }
        switch (booking.getStatus()) {
            case PENDING -> lifecycle.cancelPending(booking, reason != null ? reason : "Cancelled by customer", clock.instant());
            case CONFIRMED -> throw new BusinessRuleException("USE_REFUND_REQUEST",
                    "Paid bookings are cancelled by requesting a refund (POST /api/v1/refunds).");
            default -> throw new ConflictException("BOOKING_NOT_CANCELLABLE",
                    "Booking is already " + booking.getStatus() + ".");
        }
        auditService.record(AuditActions.BOOKING_CANCELLED, "Booking", bookingId, "reason", reason);
        notifications.publish(booking.getCustomer().getId(), NotificationType.BOOKING_CANCELLED, "Booking cancelled",
                "Booking " + booking.getReference() + " has been cancelled.", bookingId);
        return BookingMapper.toResponse(booking);
    }

    private void requireCanView(Booking booking, AppUserPrincipal actor) {
        if (booking.getCustomer().getId().equals(actor.getId()) || accessPolicy.canManage(booking.getEvent(), actor)) {
            return;
        }
        // do not reveal that the booking exists
        throw new NotFoundException("Booking", booking.getId());
    }
}
