package com.airplane.model;

import java.util.Set;

public enum MaintenanceStatus {
    SCHEDULED, IN_PROGRESS, COMPLETED, CANCELLED;

    /** Maintenance in these states takes the aircraft out of service for its window. */
    public static final Set<MaintenanceStatus> ACTIVE = Set.of(SCHEDULED, IN_PROGRESS);
}
