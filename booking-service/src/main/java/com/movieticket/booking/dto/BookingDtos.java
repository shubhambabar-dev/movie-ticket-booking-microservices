package com.movieticket.booking.dto;

import com.movieticket.booking.domain.BookingStatus;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public final class BookingDtos {

    private BookingDtos() {
    }

    public record CreateBookingRequest(
            @NotNull UUID showId,
            @NotEmpty List<String> seatIds
    ) {}

    public record BookingSeatResponse(
            String seatId,
            BigDecimal price,
            String status
    ) {}

    public record BookingResponse(
            UUID id,
            String bookingRef,
            UUID userId,
            UUID showId,
            BookingStatus status,
            BigDecimal totalAmount,
            Instant lockExpiresAt,
            Instant createdAt,
            List<BookingSeatResponse> seats
    ) {}
}
