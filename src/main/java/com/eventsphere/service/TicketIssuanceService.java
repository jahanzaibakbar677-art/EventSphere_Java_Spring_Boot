package com.eventsphere.service;

import com.eventsphere.entity.Booking;
import com.eventsphere.entity.BookingItem;
import com.eventsphere.entity.Ticket;
import com.eventsphere.repository.TicketRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/** Generates one ticket per purchased seat. Idempotent: a booking never receives tickets twice. */
@Service
public class TicketIssuanceService {

    private final TicketRepository ticketRepository;

    public TicketIssuanceService(TicketRepository ticketRepository) {
        this.ticketRepository = ticketRepository;
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public List<Ticket> issue(Booking booking, Instant now) {
        if (ticketRepository.countByBooking_Id(booking.getId()) > 0) {
            return ticketRepository.findByBooking_Id(booking.getId());
        }
        List<Ticket> tickets = new ArrayList<>();
        for (BookingItem item : booking.getItems()) {
            for (int i = 0; i < item.getQuantity(); i++) {
                tickets.add(new Ticket(ReferenceGenerator.ticket(), item, now));
            }
        }
        return ticketRepository.saveAll(tickets);
    }
}
