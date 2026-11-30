package com.eventsphere.mapper;

import com.eventsphere.config.AppProperties;
import com.eventsphere.dto.ticket.AttendeeTicketResponse;
import com.eventsphere.dto.ticket.TicketResponse;
import com.eventsphere.entity.Ticket;
import com.eventsphere.security.TicketTokenService;
import org.springframework.stereotype.Component;

@Component
public class TicketMapper {

    private final TicketTokenService tokenService;
    private final String baseUrl;

    public TicketMapper(TicketTokenService tokenService, AppProperties properties) {
        this.tokenService = tokenService;
        this.baseUrl = properties.publicBaseUrl();
    }

    /** Owner view, including the verification token encoded in the QR code. */
    public TicketResponse toOwnerResponse(Ticket t) {
        return new TicketResponse(t.getId(), t.getTicketCode(), t.getBooking().getId(), t.getBooking().getReference(),
                t.getEvent().getId(), t.getEvent().getTitle(), t.getEvent().getVenue().getName(),
                t.getEvent().getStartsAt(), t.getTicketCategory().getName(), t.getStatus(), t.getIssuedAt(),
                t.getCheckedInAt(), tokenService.createToken(t.getId()),
                baseUrl + "/api/v1/tickets/" + t.getId() + "/qr");
    }

    public AttendeeTicketResponse toAttendeeResponse(Ticket t) {
        return new AttendeeTicketResponse(t.getId(), t.getTicketCode(), t.getTicketCategory().getName(),
                t.getCustomer().getFullName(), t.getBooking().getReference(), t.getStatus(), t.getIssuedAt(),
                t.getCheckedInAt());
    }
}
