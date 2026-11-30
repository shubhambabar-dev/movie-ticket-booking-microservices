package com.movieticket.events.payload;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

public record BookingEventPayload(
        String bookingRef,
        UUID showId,
        List<String> seatIds,
        BigDecimal totalAmount,
        String status,
        String userEmail,
        String userPhone,
        String reason
) {
}
