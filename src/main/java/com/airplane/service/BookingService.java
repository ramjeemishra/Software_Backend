package com.airplane.service;

import com.airplane.dto.Requests;
import com.airplane.dto.Views.BookingView;
import com.airplane.model.*;
import com.airplane.repo.*;
import com.airplane.security.CurrentUser;
import com.airplane.web.ApiException;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.security.SecureRandom;
import java.time.*;
import java.util.List;

@Service
public class BookingService {
    /** An unpaid online booking holds its aircraft for this long before it is released. */
    public static final Duration PAYMENT_HOLD = Duration.ofMinutes(30);
    /** Customers can cancel online up to this long before departure. */
    public static final Duration CANCEL_CUTOFF = Duration.ofHours(24);
    public static final Duration POST_FLIGHT_INSPECTION = Duration.ofHours(2);
    private static final String REF_CHARS = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
    private static final SecureRandom RANDOM = new SecureRandom();

    private final BookingRepository bookings;
    private final AircraftRepository aircraft;
    private final MaintenanceRepository maintenance;
    private final UserRepository users;
    private final AircraftService aircraftService;
    private final BillingService billing;
    private final NotificationService notify;
    private final AuditService audit;
    private final Clock clock;

    public BookingService(BookingRepository bookings, AircraftRepository aircraft, MaintenanceRepository maintenance,
                          UserRepository users, AircraftService aircraftService, BillingService billing,
                          NotificationService notify, AuditService audit, Clock clock) {
        this.bookings = bookings;
        this.aircraft = aircraft;
        this.maintenance = maintenance;
        this.users = users;
        this.aircraftService = aircraftService;
        this.billing = billing;
        this.notify = notify;
        this.audit = audit;
        this.clock = clock;
    }

    public Booking get(Long id) { return bookings.findById(id).orElseThrow(() -> ApiException.notFound("Booking")); }

    /** Loads a booking and checks that a customer only touches their own bookings. */
    public Booking getFor(Long id, CurrentUser me) {
        Booking b = get(id);
        if (!me.isStaff() && !b.getCustomer().getId().equals(me.id())) throw ApiException.notFound("Booking");
        return b;
    }

    public List<BookingView> mine(CurrentUser me) {
        return bookings.findByCustomerIdOrderByDepartureTimeDesc(me.id()).stream().map(BookingView::of).toList();
    }

    public List<BookingView> list(BookingStatus status) {
        return (status == null ? bookings.findAllByOrderByCreatedAtDesc() : bookings.findByStatusOrderByDepartureTime(status))
                .stream().map(BookingView::of).toList();
    }

    public List<BookingView> departuresToday() {
        LocalDate today = LocalDate.now(clock);
        return bookings.findDeparting(today.atStartOfDay(), today.plusDays(1).atStartOfDay(), BookingStatus.CONFIRMED)
                .stream().map(BookingView::of).toList();
    }

    public List<BookingView> inFlight() {
        return bookings.findByStatusOrderByDepartureTime(BookingStatus.IN_FLIGHT).stream().map(BookingView::of).toList();
    }

    /**
     * Creates a booking. The aircraft row is locked first, then the overlap checks run inside the same
     * transaction, so two simultaneous requests for the same slot cannot both succeed (risk P1-01).
     */
    @Transactional
    public BookingView create(Requests.CreateBooking req, CurrentUser me) {
        aircraftService.validateSlot(req.departureTime(), req.hours());
        if (req.origin().trim().equalsIgnoreCase(req.destination().trim())) throw ApiException.badRequest("Origin and destination must differ");
        User customer = resolveCustomer(req.customerEmail(), me);
        Aircraft a = aircraft.findByIdForUpdate(req.aircraftId()).orElseThrow(() -> ApiException.notFound("Aircraft"));
        if (a.getStatus() != AircraftStatus.ACTIVE) {
            throw ApiException.conflict(a.getRegistration() + " is " + a.getStatus().name().toLowerCase() + " and cannot be booked");
        }
        if (req.passengers() > a.getSeats()) {
            throw ApiException.badRequest(a.getRegistration() + " seats at most " + a.getSeats() + " passengers");
        }
        LocalDateTime dep = req.departureTime();
        LocalDateTime arr = dep.plusHours(req.hours());
        if (bookings.existsOverlap(a.getId(), dep.minus(AircraftService.TURNAROUND), arr.plus(AircraftService.TURNAROUND), BookingStatus.BLOCKING, null)) {
            throw ApiException.conflict(a.getRegistration() + " is already booked for part of this time (including turnaround)");
        }
        if (maintenance.existsOverlap(a.getId(), dep, arr, MaintenanceStatus.ACTIVE, null)) {
            throw ApiException.conflict(a.getRegistration() + " is scheduled for maintenance during this time");
        }
        Booking b = new Booking();
        b.setBookingRef(newRef());
        b.setCustomer(customer);
        b.setAircraft(a);
        b.setOrigin(req.origin().trim());
        b.setDestination(req.destination().trim());
        b.setDepartureTime(dep);
        b.setArrivalTime(arr);
        b.setHours(req.hours());
        b.setPassengers(req.passengers());
        b.setSpecialRequests(req.specialRequests());
        b.setFlightCharges(AircraftService.price(a, req.hours()));
        b.setCreatedAt(Instant.now(clock));
        bookings.save(b);
        audit.log(me.email(), "BOOKING_CREATE", b.getBookingRef() + " " + a.getRegistration() + " " + b.getOrigin() + "-" + b.getDestination() + " " + dep);
        notify.send(customer, "Booking received: " + b.getBookingRef(),
                a.getModel() + " (" + a.getRegistration() + ") " + b.getOrigin() + " to " + b.getDestination() + " departing " + dep
                        + ". Please complete payment within " + PAYMENT_HOLD.toMinutes() + " minutes to confirm it.");
        return BookingView.of(b);
    }

    private User resolveCustomer(String email, CurrentUser me) {
        if (!me.isStaff()) return users.findById(me.id()).orElseThrow(() -> ApiException.notFound("User"));
        if (email == null || email.isBlank()) throw ApiException.badRequest("Staff bookings need the customer's email");
        User c = users.findByEmailIgnoreCase(email.trim()).orElseThrow(() -> ApiException.notFound("Customer account " + email));
        if (c.getRole() != Role.CUSTOMER) throw ApiException.badRequest("Bookings can only be made for customer accounts");
        return c;
    }

    @Transactional
    public BookingView cancel(Long id, CurrentUser me) {
        Booking b = getFor(id, me);
        if (b.getStatus() != BookingStatus.PENDING_PAYMENT && b.getStatus() != BookingStatus.CONFIRMED) {
            throw ApiException.badRequest("Only pending or confirmed bookings can be cancelled");
        }
        if (!me.isStaff() && LocalDateTime.now(clock).plus(CANCEL_CUTOFF).isAfter(b.getDepartureTime())) {
            throw ApiException.badRequest("Online cancellation closes " + CANCEL_CUTOFF.toHours() + " hours before departure; please contact operations");
        }
        b.setStatus(BookingStatus.CANCELLED);
        int refunded = billing.refundAll(b);
        audit.log(me.email(), "BOOKING_CANCEL", b.getBookingRef() + (refunded > 0 ? ", " + refunded + " payment(s) refunded" : ""));
        notify.send(b.getCustomer(), "Booking cancelled: " + b.getBookingRef(),
                "Your charter has been cancelled." + (refunded > 0 ? " Your payment will be refunded to the original method." : ""));
        return BookingView.of(b);
    }

    /** Operations marks a paid flight as departed. Allowed on the departure day only, for an active aircraft not in maintenance. */
    @Transactional
    public BookingView startFlight(Long id, CurrentUser me) {
        Booking b = get(id);
        if (b.getStatus() != BookingStatus.CONFIRMED) throw ApiException.badRequest("Only confirmed (paid) bookings can depart");
        LocalDate today = LocalDate.now(clock);
        if (!today.equals(b.getDepartureTime().toLocalDate())) throw ApiException.badRequest("This flight departs on " + b.getDepartureTime().toLocalDate());
        Aircraft a = b.getAircraft();
        if (a.getStatus() != AircraftStatus.ACTIVE) throw ApiException.conflict(a.getRegistration() + " is " + a.getStatus().name().toLowerCase());
        LocalDateTime now = LocalDateTime.now(clock);
        if (maintenance.existsOverlap(a.getId(), now, now.plusMinutes(1), java.util.Set.of(MaintenanceStatus.IN_PROGRESS), null)) {
            throw ApiException.conflict(a.getRegistration() + " has maintenance in progress");
        }
        b.setStatus(BookingStatus.IN_FLIGHT);
        b.setDepartedAt(Instant.now(clock));
        audit.log(me.email(), "FLIGHT_DEPART", b.getBookingRef() + " " + a.getRegistration());
        notify.send(b.getCustomer(), "Have a pleasant flight", "Flight " + b.getBookingRef() + " to " + b.getDestination() + " has departed.");
        return BookingView.of(b);
    }

    /** Completing a flight needs a settled bill; it schedules the post-flight inspection automatically. */
    @Transactional
    public BookingView completeFlight(Long id, CurrentUser me) {
        Booking b = get(id);
        if (b.getStatus() != BookingStatus.IN_FLIGHT) throw ApiException.badRequest("Only flights in the air can be completed");
        var balance = billing.invoice(b).balanceDue();
        if (balance.signum() > 0) throw ApiException.badRequest("Outstanding balance of Rs. " + balance + " must be paid before the flight is closed");
        b.setStatus(BookingStatus.COMPLETED);
        b.setCompletedAt(Instant.now(clock));
        LocalDateTime now = LocalDateTime.now(clock).withSecond(0).withNano(0);
        MaintenanceRecord m = new MaintenanceRecord(b.getAircraft(), MaintenanceType.INSPECTION,
                "Post-flight inspection after " + b.getBookingRef(), now, now.plus(POST_FLIGHT_INSPECTION));
        maintenance.save(m);
        audit.log(me.email(), "FLIGHT_COMPLETE", b.getBookingRef() + " " + b.getAircraft().getRegistration());
        notify.send(b.getCustomer(), "Thank you for flying with us", "Flight " + b.getBookingRef() + " has landed. Your final invoice is in My Bookings.");
        return BookingView.of(b);
    }

    /** Releases aircraft held by online bookings that were never paid (risk P1-02). */
    @Scheduled(fixedDelay = 60_000)
    @Transactional
    public void expireUnpaid() {
        Instant cutoff = Instant.now(clock).minus(PAYMENT_HOLD);
        for (Booking b : bookings.findByStatusOrderByDepartureTime(BookingStatus.PENDING_PAYMENT)) {
            if (b.getCreatedAt().isBefore(cutoff)) {
                b.setStatus(BookingStatus.CANCELLED);
                audit.log("system", "BOOKING_EXPIRE", b.getBookingRef() + " not paid within " + PAYMENT_HOLD.toMinutes() + " minutes");
                notify.send(b.getCustomer(), "Booking expired: " + b.getBookingRef(), "We did not receive payment in time, so the aircraft has been released.");
            }
        }
    }

    private String newRef() {
        String ref;
        do {
            StringBuilder sb = new StringBuilder("AMS-");
            for (int i = 0; i < 6; i++) sb.append(REF_CHARS.charAt(RANDOM.nextInt(REF_CHARS.length())));
            ref = sb.toString();
        } while (bookings.findByBookingRef(ref).isPresent());
        return ref;
    }
}
