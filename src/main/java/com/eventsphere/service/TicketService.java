package com.eventsphere.service;

import com.eventsphere.dto.common.PageResponse;
import com.eventsphere.dto.ticket.AttendeeTicketResponse;
import com.eventsphere.dto.ticket.TicketResponse;
import com.eventsphere.dto.ticket.TicketVerificationResponse;
import com.eventsphere.dto.ticket.TicketVerificationResponse.Result;
import com.eventsphere.entity.Event;
import com.eventsphere.entity.Ticket;
import com.eventsphere.entity.enums.TicketStatus;
import com.eventsphere.exception.BusinessRuleException;
import com.eventsphere.exception.ConflictException;
import com.eventsphere.exception.NotFoundException;
import com.eventsphere.mapper.TicketMapper;
import com.eventsphere.repository.EventRepository;
import com.eventsphere.repository.TicketRepository;
import com.eventsphere.security.AppUserPrincipal;
import com.eventsphere.security.TicketTokenService;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.util.Optional;
import java.util.UUID;

@Service
public class TicketService {

    private final TicketRepository ticketRepository;
    private final EventRepository eventRepository;
    private final TicketTokenService tokenService;
    private final TicketMapper ticketMapper;
    private final QrCodeService qrCodeService;
    private final EventAccessPolicy accessPolicy;
    private final AuditService auditService;
    private final Clock clock;

    public TicketService(TicketRepository ticketRepository, EventRepository eventRepository,
                         TicketTokenService tokenService, TicketMapper ticketMapper, QrCodeService qrCodeService,
                         EventAccessPolicy accessPolicy, AuditService auditService, Clock clock) {
        this.ticketRepository = ticketRepository;
        this.eventRepository = eventRepository;
        this.tokenService = tokenService;
        this.ticketMapper = ticketMapper;
        this.qrCodeService = qrCodeService;
        this.accessPolicy = accessPolicy;
        this.auditService = auditService;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public PageResponse<TicketResponse> listMine(AppUserPrincipal actor, Pageable pageable) {
        return PageResponse.of(ticketRepository.findByCustomer_Id(actor.getId(), pageable), ticketMapper::toOwnerResponse);
    }

    @Transactional(readOnly = true)
    public TicketResponse getMine(UUID ticketId, AppUserPrincipal actor) {
        return ticketMapper.toOwnerResponse(loadOwned(ticketId, actor));
    }

    @Transactional(readOnly = true)
    public byte[] qrCode(UUID ticketId, AppUserPrincipal actor) {
        Ticket ticket = loadOwned(ticketId, actor);
        return qrCodeService.png(tokenService.createToken(ticket.getId()));
    }

    @Transactional(readOnly = true)
    public PageResponse<AttendeeTicketResponse> attendees(UUID eventId, TicketStatus status, AppUserPrincipal actor,
                                                          Pageable pageable) {
        Event event = eventRepository.findById(eventId).orElseThrow(() -> new NotFoundException("Event", eventId));
        accessPolicy.requireCanManage(event, actor);
        var page = status != null
                ? ticketRepository.findByEvent_IdAndStatus(eventId, status, pageable)
                : ticketRepository.findByEvent_Id(eventId, pageable);
        return PageResponse.of(page, ticketMapper::toAttendeeResponse);
    }

    /**
     * Door-staff verification. Forged/unknown tokens and tickets for events the caller does not manage
     * both return INVALID, so the endpoint cannot be used to probe other organizers' tickets.
     */
    @Transactional
    public TicketVerificationResponse verify(String token, AppUserPrincipal actor) {
        Optional<Ticket> found = tokenService.verify(token).flatMap(ticketRepository::findDetailedById);
        if (found.isEmpty() || !accessPolicy.canManage(found.get().getEvent(), actor)) {
            auditService.record(AuditActions.TICKET_VERIFIED, "Ticket", null, "result", Result.INVALID);
            return TicketVerificationResponse.invalid();
        }
        Ticket ticket = found.get();
        TicketVerificationResponse response = toVerification(ticket);
        auditService.record(AuditActions.TICKET_VERIFIED, "Ticket", ticket.getId(), "result", response.result());
        return response;
    }

    /** Marks a VALID ticket as USED with an atomic conditional update; a second check-in is rejected. */
    @Transactional
    public TicketVerificationResponse checkIn(UUID ticketId, AppUserPrincipal actor) {
        Ticket ticket = ticketRepository.findDetailedById(ticketId).orElseThrow(() -> new NotFoundException("Ticket", ticketId));
        accessPolicy.requireCanManage(ticket.getEvent(), actor);
        if (ticket.getEvent().isCancelled()) {
            throw new BusinessRuleException("EVENT_CANCELLED", "The event has been cancelled; tickets are not admissible.");
        }
        int updated = ticketRepository.checkIn(ticketId, actor.getId(), clock.instant());
        Ticket current = ticketRepository.findDetailedById(ticketId).orElseThrow();
        if (updated == 0) {
            if (current.getStatus() == TicketStatus.USED) {
                throw new ConflictException("TICKET_ALREADY_USED", "Ticket was already checked in at " + current.getCheckedInAt() + ".");
            }
            throw new ConflictException("TICKET_NOT_VALID", "Ticket is " + current.getStatus() + " and cannot be checked in.");
        }
        auditService.record(AuditActions.TICKET_CHECKED_IN, "Ticket", ticketId, "eventId", current.getEvent().getId());
        return new TicketVerificationResponse(Result.VALID, true, current.getId(), current.getTicketCode(),
                current.getEvent().getId(), current.getEvent().getTitle(), current.getTicketCategory().getName(),
                current.getStatus(), current.getCheckedInAt(), "Checked in");
    }

    private TicketVerificationResponse toVerification(Ticket t) {
        Result result;
        String message;
        if (t.getEvent().isCancelled()) {
            result = Result.EVENT_CANCELLED;
            message = "Event has been cancelled";
        } else {
            switch (t.getStatus()) {
                case VALID -> { result = Result.VALID; message = "Ticket is valid for entry"; }
                case USED -> { result = Result.ALREADY_USED; message = "Ticket was already used"; }
                case REFUNDED -> { result = Result.REFUNDED; message = "Ticket was refunded"; }
                default -> { result = Result.CANCELLED; message = "Ticket was cancelled"; }
            }
        }
        return new TicketVerificationResponse(result, result == Result.VALID, t.getId(), t.getTicketCode(),
                t.getEvent().getId(), t.getEvent().getTitle(), t.getTicketCategory().getName(), t.getStatus(),
                t.getCheckedInAt(), message);
    }

    private Ticket loadOwned(UUID ticketId, AppUserPrincipal actor) {
        return ticketRepository.findDetailedById(ticketId)
                .filter(t -> t.getCustomer().getId().equals(actor.getId()) || actor.isAdmin())
                .orElseThrow(() -> new NotFoundException("Ticket", ticketId));
    }
}
