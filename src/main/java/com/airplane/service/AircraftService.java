package com.airplane.service;

import com.airplane.dto.Requests;
import com.airplane.dto.Views.AircraftView;
import com.airplane.dto.Views.AvailableAircraft;
import com.airplane.model.*;
import com.airplane.repo.AircraftRepository;
import com.airplane.repo.BookingRepository;
import com.airplane.repo.MaintenanceRepository;
import com.airplane.security.CurrentUser;
import com.airplane.web.ApiException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Fleet management, availability search and charter pricing. */
@Service
public class AircraftService {
    /** Ground time kept free before and after every booking for refuelling, cleaning and the post-flight inspection. */
    public static final Duration TURNAROUND = Duration.ofHours(2);
    public static final Duration MIN_NOTICE = Duration.ofHours(2);
    public static final int MAX_DAYS_AHEAD = 180;
    public static final BigDecimal TAX_RATE = new BigDecimal("0.18");

    private final AircraftRepository aircraft;
    private final BookingRepository bookings;
    private final MaintenanceRepository maintenance;
    private final AuditService audit;
    private final Clock clock;

    public AircraftService(AircraftRepository aircraft, BookingRepository bookings, MaintenanceRepository maintenance,
                           AuditService audit, Clock clock) {
        this.aircraft = aircraft;
        this.bookings = bookings;
        this.maintenance = maintenance;
        this.audit = audit;
        this.clock = clock;
    }

    public Aircraft get(Long id) { return aircraft.findById(id).orElseThrow(() -> ApiException.notFound("Aircraft")); }

    public List<AircraftView> list() { return aircraft.findAllByOrderByRegistration().stream().map(AircraftView::of).toList(); }

    @Transactional
    public AircraftView create(Requests.AircraftBody b, CurrentUser me) {
        if (aircraft.existsByRegistrationIgnoreCase(b.registration())) throw ApiException.conflict("Registration " + b.registration() + " already exists");
        Aircraft a = aircraft.save(new Aircraft(b.registration(), b.model().trim(), b.manufacturer().trim(), b.category(), b.seats(),
                b.rangeKm(), b.cruiseSpeedKmh(), b.hourlyRate(), b.homeBase(), b.description()));
        audit.log(me.email(), "AIRCRAFT_CREATE", a.getRegistration() + " " + a.getModel() + " @ " + a.getHourlyRate() + "/h");
        return AircraftView.of(a);
    }

    @Transactional
    public AircraftView update(Long id, Requests.AircraftBody b, CurrentUser me) {
        Aircraft a = get(id);
        if (!a.getRegistration().equalsIgnoreCase(b.registration()) && aircraft.existsByRegistrationIgnoreCase(b.registration())) {
            throw ApiException.conflict("Registration " + b.registration() + " already exists");
        }
        BigDecimal oldRate = a.getHourlyRate();
        a.setRegistration(b.registration());
        a.setModel(b.model().trim());
        a.setManufacturer(b.manufacturer().trim());
        a.setCategory(b.category());
        a.setSeats(b.seats());
        a.setRangeKm(b.rangeKm());
        a.setCruiseSpeedKmh(b.cruiseSpeedKmh());
        a.setHourlyRate(b.hourlyRate());
        a.setHomeBase(b.homeBase());
        a.setDescription(b.description());
        audit.log(me.email(), "AIRCRAFT_UPDATE", a.getRegistration() + " rate " + oldRate + " -> " + b.hourlyRate());
        return AircraftView.of(a);
    }

    /** GROUNDED stops new bookings and departures; RETIRED is only allowed with no current or upcoming bookings. */
    @Transactional
    public AircraftView setStatus(Long id, AircraftStatus status, CurrentUser me) {
        Aircraft a = aircraft.findByIdForUpdate(id).orElseThrow(() -> ApiException.notFound("Aircraft"));
        if (status == AircraftStatus.RETIRED) {
            LocalDateTime now = LocalDateTime.now(clock);
            if (bookings.existsOverlap(id, now, now.plusYears(5), BookingStatus.BLOCKING, null)) {
                throw ApiException.conflict(a.getRegistration() + " has current or upcoming bookings; cancel or move them first");
            }
        }
        AircraftStatus old = a.getStatus();
        a.setStatus(status);
        audit.log(me.email(), "AIRCRAFT_STATUS", a.getRegistration() + " " + old + " -> " + status);
        return AircraftView.of(a);
    }

    /** Active aircraft with enough seats that have no booking (plus turnaround) or maintenance in the requested slot. */
    public List<AvailableAircraft> available(LocalDateTime departure, int hours, int passengers, AircraftCategory category) {
        validateSlot(departure, hours);
        LocalDateTime arrival = departure.plusHours(hours);
        Set<Long> busy = new HashSet<>(bookings.findBusyAircraftIds(departure.minus(TURNAROUND), arrival.plus(TURNAROUND), BookingStatus.BLOCKING));
        busy.addAll(maintenance.findBusyAircraftIds(departure, arrival, MaintenanceStatus.ACTIVE));
        return aircraft.findAllByOrderByRegistration().stream()
                .filter(a -> a.getStatus() == AircraftStatus.ACTIVE)
                .filter(a -> !busy.contains(a.getId()))
                .filter(a -> a.getSeats() >= passengers)
                .filter(a -> category == null || a.getCategory() == category)
                .map(a -> quote(a, hours))
                .toList();
    }

    public static AvailableAircraft quote(Aircraft a, int hours) {
        BigDecimal charges = price(a, hours);
        BigDecimal tax = charges.multiply(TAX_RATE).setScale(2, RoundingMode.HALF_UP);
        return new AvailableAircraft(AircraftView.of(a), hours, charges, tax, charges.add(tax));
    }

    public static BigDecimal price(Aircraft a, int hours) {
        return a.getHourlyRate().multiply(BigDecimal.valueOf(hours)).setScale(2, RoundingMode.HALF_UP);
    }

    public void validateSlot(LocalDateTime departure, int hours) {
        if (departure == null) throw ApiException.badRequest("Departure time is required");
        if (hours < 1 || hours > 72) throw ApiException.badRequest("A charter can be from 1 to 72 hours");
        LocalDateTime now = LocalDateTime.now(clock);
        if (departure.isBefore(now.plus(MIN_NOTICE))) {
            throw ApiException.badRequest("Departure must be at least " + MIN_NOTICE.toHours() + " hours from now");
        }
        if (departure.isAfter(now.plusDays(MAX_DAYS_AHEAD))) {
            throw ApiException.badRequest("Bookings open at most " + MAX_DAYS_AHEAD + " days ahead");
        }
    }
}
