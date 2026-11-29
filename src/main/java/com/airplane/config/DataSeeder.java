package com.airplane.config;

import com.airplane.model.*;
import com.airplane.repo.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.*;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;

/**
 * Loads demo data into an empty database so the app can be tried straight away.
 * Demo logins (all use password Airplane@123): admin@airplane.com, ops@airplane.com,
 * engineer@airplane.com, customer@airplane.com.
 */
@Component
@ConditionalOnProperty(name = "app.seed", havingValue = "true")
public class DataSeeder implements ApplicationRunner {
    public static final String DEMO_PASSWORD = "Airplane@123";
    private static final Logger log = LoggerFactory.getLogger(DataSeeder.class);

    private final UserRepository users;
    private final AircraftRepository aircraft;
    private final BookingRepository bookings;
    private final BookingChargeRepository charges;
    private final PaymentRepository payments;
    private final MaintenanceRepository maintenance;
    private final PasswordEncoder encoder;
    private final Clock clock;

    public DataSeeder(UserRepository users, AircraftRepository aircraft, BookingRepository bookings, BookingChargeRepository charges,
                      PaymentRepository payments, MaintenanceRepository maintenance, PasswordEncoder encoder, Clock clock) {
        this.users = users;
        this.aircraft = aircraft;
        this.bookings = bookings;
        this.charges = charges;
        this.payments = payments;
        this.maintenance = maintenance;
        this.encoder = encoder;
        this.clock = clock;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (users.count() > 0) return;
        String pw = encoder.encode(DEMO_PASSWORD);
        users.save(new User("Fleet Administrator", "admin@airplane.com", pw, "9100000001", Role.ADMIN));
        users.save(new User("Kabir Operations", "ops@airplane.com", pw, "9100000002", Role.OPERATIONS));
        User eng = users.save(new User("Neha Engineer", "engineer@airplane.com", pw, "9100000003", Role.ENGINEER));
        User cust = users.save(new User("Demo Customer", "customer@airplane.com", pw, "9100000004", Role.CUSTOMER));
        User cust2 = users.save(new User("Anika Rao", "anika@example.com", pw, "9100000005", Role.CUSTOMER));

        List<Aircraft> fleet = aircraft.saveAll(List.of(
                ac("VT-AMA", "PC-12 NGX", "Pilatus", AircraftCategory.TURBOPROP, 8, 3400, 528, "95000", "BOM", "Single-engine turboprop, short runways and regional hops."),
                ac("VT-AMB", "King Air 350i", "Textron Aviation", AircraftCategory.TURBOPROP, 9, 3300, 578, "110000", "DEL", "Twin turboprop with a quiet cabin and large baggage hold."),
                ac("VT-AMC", "Citation CJ3+", "Textron Aviation", AircraftCategory.LIGHT_JET, 7, 3800, 770, "165000", "BOM", "Light jet for quick business trips across India."),
                ac("VT-AMD", "Phenom 300E", "Embraer", AircraftCategory.LIGHT_JET, 8, 3700, 839, "180000", "BLR", "Fast light jet with an enclosed lavatory."),
                ac("VT-AME", "Challenger 350", "Bombardier", AircraftCategory.MIDSIZE_JET, 10, 5900, 870, "290000", "DEL", "Super-midsize jet with a flat floor and Wi-Fi."),
                ac("VT-AMF", "Falcon 2000LXS", "Dassault", AircraftCategory.MIDSIZE_JET, 10, 7400, 882, "340000", "BOM", "Wide cabin, reaches the Middle East non-stop."),
                ac("VT-AMG", "G550", "Gulfstream", AircraftCategory.HEAVY_JET, 14, 12500, 904, "520000", "DEL", "Long-range jet with sleeping berths for Europe non-stop."),
                ac("VT-AMH", "Legacy 650E", "Embraer", AircraftCategory.HEAVY_JET, 13, 7200, 834, "410000", "HYD", "Large-cabin jet with three seating zones.")));
        Aircraft amA = fleet.get(0), amB = fleet.get(1), amC = fleet.get(2), amD = fleet.get(3), amE = fleet.get(4),
                amF = fleet.get(5), amG = fleet.get(6), amH = fleet.get(7);
        amH.setStatus(AircraftStatus.GROUNDED);

        LocalDate today = LocalDate.now(clock);
        LocalDateTime now = LocalDateTime.now(clock).truncatedTo(ChronoUnit.HOURS);
        Instant nowI = Instant.now(clock);

        // departs today: operations can mark it departed
        paid(booking("AMS-DEMO01", cust, amC, "Mumbai (BOM)", "Goa (GOX)", today.atTime(20, 0), 2, 4, BookingStatus.CONFIRMED), nowI.minus(Duration.ofDays(3)));
        // in the air now
        Booking air = booking("AMS-DEMO02", cust2, amE, "Delhi (DEL)", "Dubai (DXB)", now.minusHours(1), 4, 6, BookingStatus.IN_FLIGHT);
        air.setDepartedAt(nowI.minus(Duration.ofHours(1)));
        paid(air, nowI.minus(Duration.ofDays(6)));
        // upcoming long-haul charter
        paid(booking("AMS-DEMO03", cust, amG, "Mumbai (BOM)", "London (LTN)", today.plusDays(12).atTime(9, 0), 10, 8, BookingStatus.CONFIRMED), nowI.minus(Duration.ofDays(1)));
        // past flights for the reports
        completed(booking("AMS-DEMO04", cust, amA, "Mumbai (BOM)", "Udaipur (UDR)", today.minusDays(12).atTime(9, 0), 2, 5, BookingStatus.COMPLETED), nowI.minus(Duration.ofDays(15)), null);
        completed(booking("AMS-DEMO05", cust2, amD, "Bengaluru (BLR)", "Chennai (MAA)", today.minusDays(5).atTime(14, 0), 2, 3, BookingStatus.COMPLETED), nowI.minus(Duration.ofDays(8)), "In-flight catering");
        completed(booking("AMS-DEMO06", cust2, amF, "Delhi (DEL)", "Mumbai (BOM)", today.minusDays(20).atTime(7, 0), 3, 7, BookingStatus.COMPLETED), nowI.minus(Duration.ofDays(22)), null);
        completed(booking("AMS-DEMO07", cust, amC, "Mumbai (BOM)", "Hyderabad (HYD)", today.minusDays(2).atTime(11, 0), 2, 2, BookingStatus.COMPLETED), nowI.minus(Duration.ofDays(4)), null);

        MaintenanceRecord check = new MaintenanceRecord(amB, MaintenanceType.SCHEDULED_CHECK, "200-hour scheduled check", now.minusDays(1), now.plusDays(2));
        check.setStatus(MaintenanceStatus.IN_PROGRESS);
        check.setEngineer(eng);
        check.setNotes("Engine borescope and propeller inspection.");
        MaintenanceRecord repair = new MaintenanceRecord(amH, MaintenanceType.REPAIR, "Hydraulic pump replacement", now.plusDays(1), now.plusDays(4));
        repair.setNotes("Aircraft grounded after low hydraulic pressure warning.");
        MaintenanceRecord future = new MaintenanceRecord(amC, MaintenanceType.SCHEDULED_CHECK, "Annual airworthiness check", today.plusDays(20).atTime(8, 0), today.plusDays(22).atTime(18, 0));
        future.setEngineer(eng);
        MaintenanceRecord done = new MaintenanceRecord(amA, MaintenanceType.INSPECTION, "Post-flight inspection after AMS-DEMO04",
                today.minusDays(12).atTime(11, 0), today.minusDays(12).atTime(13, 0));
        done.setStatus(MaintenanceStatus.COMPLETED);
        done.setEngineer(eng);
        done.setCompletedAt(nowI.minus(Duration.ofDays(12)));
        maintenance.saveAll(List.of(check, repair, future, done));
        log.info("Demo data loaded: 5 users, 8 aircraft, 7 bookings, 4 maintenance records. Password for all demo users: {}", DEMO_PASSWORD);
    }

    private static Aircraft ac(String reg, String model, String maker, AircraftCategory cat, int seats, int range, int speed,
                               String rate, String base, String desc) {
        return new Aircraft(reg, model, maker, cat, seats, range, speed, new BigDecimal(rate), base, desc);
    }

    private Booking booking(String ref, User customer, Aircraft a, String from, String to, LocalDateTime dep, int hours,
                            int pax, BookingStatus status) {
        Booking b = new Booking();
        b.setBookingRef(ref);
        b.setCustomer(customer);
        b.setAircraft(a);
        b.setOrigin(from);
        b.setDestination(to);
        b.setDepartureTime(dep);
        b.setArrivalTime(dep.plusHours(hours));
        b.setHours(hours);
        b.setPassengers(pax);
        b.setStatus(status);
        b.setFlightCharges(a.getHourlyRate().multiply(BigDecimal.valueOf(hours)));
        return bookings.save(b);
    }

    private void completed(Booking b, Instant paidAt, String extra) {
        b.setDepartedAt(b.getDepartureTime().atZone(clock.getZone()).toInstant());
        b.setCompletedAt(b.getArrivalTime().atZone(clock.getZone()).toInstant());
        BigDecimal subtotal = b.getFlightCharges();
        if (extra != null) {
            BigDecimal amt = new BigDecimal("12000.00");
            charges.save(new BookingCharge(b, extra, amt));
            subtotal = subtotal.add(amt);
        }
        pay(b, subtotal, paidAt);
    }

    private void paid(Booking b, Instant at) { pay(b, b.getFlightCharges(), at); }

    private void pay(Booking b, BigDecimal subtotal, Instant at) {
        b.setCreatedAt(at.minus(Duration.ofMinutes(5)));
        Payment p = new Payment();
        p.setBooking(b);
        p.setAmount(subtotal.multiply(new BigDecimal("1.18")).setScale(2, RoundingMode.HALF_UP));
        p.setMethod(PaymentMethod.CARD);
        p.setStatus(PaymentStatus.SUCCESS);
        p.setIdempotencyKey("seed-" + b.getBookingRef());
        p.setTransactionId("TXN-" + UUID.randomUUID().toString().substring(0, 12).toUpperCase());
        p.setCreatedAt(at);
        payments.save(p);
    }
}
