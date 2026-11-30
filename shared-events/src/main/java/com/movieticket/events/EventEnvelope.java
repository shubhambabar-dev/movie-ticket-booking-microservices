package com.movieticket.events;

import java.time.Instant;
import java.util.UUID;

/**
 * Standard event envelope wrapping every Kafka message across the system.
 */
public record EventEnvelope<T>(
        UUID eventId,
        String eventType,
        int version,
        Instant occurredAt,
        String correlationId,
        UUID bookingId,
        UUID userId,
        T payload
) {
    public static <T> EventEnvelope<T> of(
            String eventType,
            String correlationId,
            UUID bookingId,
            UUID userId,
            T payload
    ) {
        return new EventEnvelope<>(
                UUID.randomUUID(),
                eventType,
                1,
                Instant.now(),
                correlationId,
                bookingId,
                userId,
                payload
        );
    }
}
