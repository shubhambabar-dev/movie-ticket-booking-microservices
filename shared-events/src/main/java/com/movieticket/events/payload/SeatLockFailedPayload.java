package com.movieticket.events.payload;

import java.util.List;
import java.util.UUID;

public record SeatLockFailedPayload(
        UUID showId,
        List<String> requestedSeatIds,
        List<String> conflictingSeatIds,
        String reason
) {
}
