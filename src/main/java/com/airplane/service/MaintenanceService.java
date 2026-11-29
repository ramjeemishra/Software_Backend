package com.airplane.service;

import com.airplane.dto.Requests;
import com.airplane.dto.Views.MaintenanceView;
import com.airplane.model.*;
import com.airplane.repo.AircraftRepository;
import com.airplane.repo.BookingRepository;
import com.airplane.repo.MaintenanceRepository;
import com.airplane.repo.UserRepository;
import com.airplane.security.CurrentUser;
import com.airplane.web.ApiException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.List;

/** Maintenance windows. An aircraft cannot be booked during active maintenance, and maintenance cannot be placed over a live booking. */
@Service
public class MaintenanceService {
    public static final Duration MAX_WINDOW = Duration.ofDays(30);

    private final MaintenanceRepository maintenance;
    private final AircraftRepository aircraft;
    private final BookingRepository bookings;
    private final UserRepository users;
    private final AuditService audit;
    private final Clock clock;

    public MaintenanceService(MaintenanceRepository maintenance, AircraftRepository aircraft, BookingRepository bookings,
                              UserRepository users, AuditService audit, Clock clock) {
        this.maintenance = maintenance;
        this.aircraft = aircraft;
        this.bookings = bookings;
        this.users = users;
        this.audit = audit;
        this.clock = clock;
    }

    public MaintenanceRecord get(Long id) { return maintenance.findById(id).orElseThrow(() -> ApiException.notFound("Maintenance record")); }

    public List<MaintenanceView> list(boolean openOnly) {
        return (openOnly ? maintenance.findByStatusInOrderByStartTime(MaintenanceStatus.ACTIVE) : maintenance.findAllByOrderByStartTimeDesc())
                .stream().map(MaintenanceView::of).toList();
    }

    public List<MaintenanceView> forAircraft(Long aircraftId) {
        return maintenance.findByAircraftIdOrderByStartTimeDesc(aircraftId).stream().map(MaintenanceView::of).toList();
    }

    @Transactional
    public MaintenanceView create(Requests.CreateMaintenance req, CurrentUser me) {
        if (!req.endTime().isAfter(req.startTime())) throw ApiException.badRequest("End time must be after start time");
        if (Duration.between(req.startTime(), req.endTime()).compareTo(MAX_WINDOW) > 0) {
            throw ApiException.badRequest("A maintenance window can be at most " + MAX_WINDOW.toDays() + " days");
        }
        if (!req.endTime().isAfter(LocalDateTime.now(clock))) throw ApiException.badRequest("The maintenance window has already ended");
        Aircraft a = aircraft.findByIdForUpdate(req.aircraftId()).orElseThrow(() -> ApiException.notFound("Aircraft"));
        if (a.getStatus() == AircraftStatus.RETIRED) throw ApiException.badRequest(a.getRegistration() + " is retired");
        if (bookings.existsOverlap(a.getId(), req.startTime(), req.endTime(), BookingStatus.BLOCKING, null)) {
            throw ApiException.conflict(a.getRegistration() + " has a booking during this window; move the maintenance or the booking");
        }
        if (maintenance.existsOverlap(a.getId(), req.startTime(), req.endTime(), MaintenanceStatus.ACTIVE, null)) {
            throw ApiException.conflict(a.getRegistration() + " already has maintenance scheduled in this window");
        }
        MaintenanceRecord m = new MaintenanceRecord(a, req.type(), req.title().trim(), req.startTime(), req.endTime());
        m.setNotes(req.notes());
        if (req.engineerId() != null) m.setEngineer(engineer(req.engineerId()));
        maintenance.save(m);
        audit.log(me.email(), "MAINTENANCE_CREATE", a.getRegistration() + " " + m.getType() + " " + m.getStartTime() + " to " + m.getEndTime());
        return MaintenanceView.of(m);
    }

    @Transactional
    public MaintenanceView assign(Long id, Long engineerId, CurrentUser me) {
        MaintenanceRecord m = get(id);
        if (!MaintenanceStatus.ACTIVE.contains(m.getStatus())) throw ApiException.badRequest("Closed maintenance cannot be reassigned");
        m.setEngineer(engineerId == null ? null : engineer(engineerId));
        audit.log(me.email(), "MAINTENANCE_ASSIGN", m.getAircraft().getRegistration() + " #" + m.getId() + " -> "
                + (m.getEngineer() == null ? "unassigned" : m.getEngineer().getEmail()));
        return MaintenanceView.of(m);
    }

    /** SCHEDULED -> IN_PROGRESS -> COMPLETED, or cancelled before completion. Engineers work only on their own or unassigned jobs. */
    @Transactional
    public MaintenanceView setStatus(Long id, MaintenanceStatus status, String notes, CurrentUser me) {
        MaintenanceRecord m = get(id);
        if (me.role() == Role.ENGINEER) {
            if (m.getEngineer() != null && !m.getEngineer().getId().equals(me.id())) throw ApiException.forbidden("This job is assigned to another engineer");
            if (status == MaintenanceStatus.CANCELLED) throw ApiException.forbidden("Only operations can cancel maintenance");
            if (m.getEngineer() == null) m.setEngineer(users.findById(me.id()).orElseThrow());
        }
        MaintenanceStatus old = m.getStatus();
        boolean ok = switch (status) {
            case IN_PROGRESS -> old == MaintenanceStatus.SCHEDULED;
            case COMPLETED -> old == MaintenanceStatus.IN_PROGRESS;
            case CANCELLED -> old == MaintenanceStatus.SCHEDULED || old == MaintenanceStatus.IN_PROGRESS;
            case SCHEDULED -> false;
        };
        if (!ok) throw ApiException.badRequest("Cannot change maintenance from " + old + " to " + status);
        m.setStatus(status);
        if (notes != null && !notes.isBlank()) m.setNotes(notes.trim());
        if (status == MaintenanceStatus.COMPLETED) m.setCompletedAt(Instant.now(clock));
        audit.log(me.email(), "MAINTENANCE_STATUS", m.getAircraft().getRegistration() + " #" + m.getId() + " " + old + " -> " + status);
        return MaintenanceView.of(m);
    }

    private User engineer(Long id) {
        User u = users.findById(id).orElseThrow(() -> ApiException.notFound("Engineer"));
        if (u.getRole() != Role.ENGINEER || !u.isActive()) throw ApiException.badRequest(u.getFullName() + " is not an active engineer");
        return u;
    }
}
