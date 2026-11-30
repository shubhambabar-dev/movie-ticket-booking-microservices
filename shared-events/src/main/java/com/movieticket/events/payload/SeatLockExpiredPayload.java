package com.movieticket.events.payload;

import java.util.List;
import java.util.UUID;

public record SeatLockExpiredPayload(
        UUID showId,
        List<String> seatIds
) {
}
