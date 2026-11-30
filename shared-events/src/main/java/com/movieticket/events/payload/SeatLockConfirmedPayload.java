package com.movieticket.events.payload;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record SeatLockConfirmedPayload(
        UUID showId,
        List<String> seatIds,
        Instant lockExpiresAt
) {
}
