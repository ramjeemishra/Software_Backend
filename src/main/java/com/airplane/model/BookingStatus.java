package com.airplane.model;

import java.util.Set;

public enum BookingStatus {
    PENDING_PAYMENT, CONFIRMED, IN_FLIGHT, COMPLETED, CANCELLED;

    /** Bookings in these states hold the aircraft for their time slot. */
    public static final Set<BookingStatus> BLOCKING = Set.of(PENDING_PAYMENT, CONFIRMED, IN_FLIGHT);
}
