package com.labslot.backend.booking;

import java.util.List;
import org.springframework.data.domain.Page;

/**
 * Paginated booking list response.
 */
public record BookingPageResponse(
        List<BookingResponse> content,
        int page,
        int size,
        long totalElements,
        int totalPages,
        boolean first,
        boolean last
) {
    public static BookingPageResponse from(Page<Booking> bookingPage) {
        return new BookingPageResponse(
                bookingPage.getContent().stream().map(BookingResponse::from).toList(),
                bookingPage.getNumber(),
                bookingPage.getSize(),
                bookingPage.getTotalElements(),
                bookingPage.getTotalPages(),
                bookingPage.isFirst(),
                bookingPage.isLast()
        );
    }
}
