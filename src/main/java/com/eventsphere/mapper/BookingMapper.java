package com.eventsphere.mapper;

import com.eventsphere.dto.booking.BookingResponse;
import com.eventsphere.entity.Booking;

public final class BookingMapper {

    private BookingMapper() {
    }

    public static BookingResponse toResponse(Booking b) {
        var items = b.getItems().stream()
                .map(i -> new BookingResponse.Item(i.getId(), i.getTicketCategory().getId(),
                        i.getTicketCategory().getName(), i.getQuantity(), i.getUnitPrice(), i.getLineTotal()))
                .toList();
        return new BookingResponse(b.getId(), b.getReference(), b.getEvent().getId(), b.getEvent().getTitle(),
                b.getEvent().getStartsAt(), b.getCustomer().getId(), b.getStatus(), b.getTotalAmount(),
                b.getCurrency(), b.getExpiresAt(), b.getConfirmedAt(), b.getCancelledAt(), b.getCancellationReason(),
                items, b.getCreatedAt());
    }
}
