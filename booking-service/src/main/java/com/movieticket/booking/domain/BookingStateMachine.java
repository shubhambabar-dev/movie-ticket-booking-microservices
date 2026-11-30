package com.movieticket.booking.domain;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.Set;

/**
 * Enforces valid booking lifecycle transitions.
 */
@Component
public class BookingStateMachine {

    private static final Logger log = LoggerFactory.getLogger(BookingStateMachine.class);

    private static final Map<BookingStatus, Set<BookingStatus>> ALLOWED_TRANSITIONS = Map.of(
            BookingStatus.PENDING_LOCK, Set.of(BookingStatus.LOCKED, BookingStatus.FAILED),
            BookingStatus.LOCKED, Set.of(BookingStatus.CONFIRMED, BookingStatus.EXPIRED, BookingStatus.CANCELLED),
            BookingStatus.CONFIRMED, Set.of(BookingStatus.CANCELLED),
            BookingStatus.FAILED, Set.of(),
            BookingStatus.EXPIRED, Set.of(),
            BookingStatus.CANCELLED, Set.of()
    );

    public boolean canTransition(BookingStatus from, BookingStatus to) {
        return ALLOWED_TRANSITIONS.getOrDefault(from, Set.of()).contains(to);
    }

    public BookingStatus transition(BookingStatus from, BookingStatus to) {
        if (!canTransition(from, to)) {
            log.warn("Rejected invalid booking state transition: {} -> {}", from, to);
            throw new IllegalStateException("Invalid booking transition from " + from + " to " + to);
        }
        return to;
    }
}
