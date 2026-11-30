package com.movieticket.events;

/**
 * Canonical event type identifiers for EventEnvelope.eventType.
 */
public final class EventTypes {

    private EventTypes() {
    }

    public static final String SEAT_LOCK_REQUESTED = "SEAT_LOCK_REQUESTED";
    public static final String SEAT_LOCK_CONFIRMED = "SEAT_LOCK_CONFIRMED";
    public static final String SEAT_LOCK_FAILED = "SEAT_LOCK_FAILED";
    public static final String SEAT_LOCK_EXPIRED = "SEAT_LOCK_EXPIRED";
    public static final String BOOKING_CONFIRMED = "BOOKING_CONFIRMED";
    public static final String BOOKING_FAILED = "BOOKING_FAILED";
    public static final String BOOKING_EXPIRED = "BOOKING_EXPIRED";
    public static final String BOOKING_CANCELLED = "BOOKING_CANCELLED";
    public static final String PAYMENT_SUCCEEDED = "PAYMENT_SUCCEEDED";
    public static final String PAYMENT_FAILED = "PAYMENT_FAILED";
    public static final String PAYMENT_REFUND_REQUESTED = "PAYMENT_REFUND_REQUESTED";
}
