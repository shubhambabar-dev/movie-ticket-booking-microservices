package com.movieticket.booking.domain;

public enum BookingStatus {
    PENDING_LOCK,
    LOCKED,
    FAILED,
    CONFIRMED,
    EXPIRED,
    CANCELLED
}
