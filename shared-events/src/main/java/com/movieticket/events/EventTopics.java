package com.movieticket.events;

/**
 * Canonical Kafka topic names used across all microservices.
 */
public final class EventTopics {

    private EventTopics() {
    }

    public static final String SEAT_LOCK_REQUESTED = "seat-lock-requested";
    public static final String SEAT_LOCK_CONFIRMED = "seat-lock-confirmed";
    public static final String SEAT_LOCK_FAILED = "seat-lock-failed";
    public static final String SEAT_LOCK_EXPIRED = "seat-lock-expired";
    public static final String BOOKING_EVENTS = "booking-events";
    public static final String BOOKING_EVENTS_DLQ = "booking-events-dlq";
    public static final String PAYMENT_SUCCEEDED = "payment-succeeded";
    public static final String PAYMENT_FAILED = "payment-failed";
    public static final String PAYMENT_REFUND_REQUESTED = "payment-refund-requested";
}
