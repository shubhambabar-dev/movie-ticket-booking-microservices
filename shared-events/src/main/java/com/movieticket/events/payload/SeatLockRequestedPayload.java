package com.movieticket.events.payload;

import java.util.List;
import java.util.UUID;

public record SeatLockRequestedPayload(
        UUID showId,
        List<String> seatIds,
        String idempotencyKey,
        long ttlSeconds
) {
}
