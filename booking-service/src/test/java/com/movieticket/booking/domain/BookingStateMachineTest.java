package com.movieticket.booking.domain;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class BookingStateMachineTest {

    private final BookingStateMachine stateMachine = new BookingStateMachine();

    @Test
    void allowsValidTransitions() {
        assertEquals(BookingStatus.LOCKED, stateMachine.transition(BookingStatus.PENDING_LOCK, BookingStatus.LOCKED));
        assertEquals(BookingStatus.FAILED, stateMachine.transition(BookingStatus.PENDING_LOCK, BookingStatus.FAILED));
        assertEquals(BookingStatus.CONFIRMED, stateMachine.transition(BookingStatus.LOCKED, BookingStatus.CONFIRMED));
        assertEquals(BookingStatus.EXPIRED, stateMachine.transition(BookingStatus.LOCKED, BookingStatus.EXPIRED));
        assertEquals(BookingStatus.CANCELLED, stateMachine.transition(BookingStatus.LOCKED, BookingStatus.CANCELLED));
        assertEquals(BookingStatus.CANCELLED, stateMachine.transition(BookingStatus.CONFIRMED, BookingStatus.CANCELLED));
    }

    @Test
    void rejectsInvalidTransitions() {
        assertThrows(IllegalStateException.class,
                () -> stateMachine.transition(BookingStatus.PENDING_LOCK, BookingStatus.CONFIRMED));
        assertThrows(IllegalStateException.class,
                () -> stateMachine.transition(BookingStatus.EXPIRED, BookingStatus.CONFIRMED));
        assertThrows(IllegalStateException.class,
                () -> stateMachine.transition(BookingStatus.CANCELLED, BookingStatus.LOCKED));
        assertThrows(IllegalStateException.class,
                () -> stateMachine.transition(BookingStatus.FAILED, BookingStatus.LOCKED));
    }
}
