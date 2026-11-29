package com.airplane.service;

import com.airplane.dto.Views.*;
import com.airplane.model.*;
import com.airplane.repo.*;
import com.airplane.web.ApiException;
import org.springframework.stereotype.Service;
import java.math.BigDecimal;
import java.time.*;
import java.util.*;
import java.util.stream.Collectors;

/** The four reports from the COCOMO estimate (booking summary, utilization, payment transactions, maintenance schedule) and the dashboard. */
@Service
public class ReportService {
    private static final int MAX_RANGE_DAYS = 366;
    /** Utilization is measured against a 12-hour operating day per aircraft. */
    public static final int OPERATING_HOURS_PER_DAY = 12;
    private static final Set<BookingStatus> FLOWN_OR_SOLD = EnumSet.of(BookingStatus.CONFIRMED, BookingStatus.IN_FLIGHT, BookingStatus.COMPLETED);

    private final AircraftRepository aircraft;
    private final BookingRepository bookings;
    private final PaymentRepository payments;
    private final MaintenanceRepository maintenance;
    private final Clock clock;

    public ReportService(AircraftRepository aircraft, BookingRepository bookings, PaymentRepository payments,
                         MaintenanceRepository maintenance, Clock clock) {
        this.aircraft = aircraft;
        this.bookings = bookings;
        this.payments = payments;
        this.maintenance = maintenance;
        this.clock = clock;
    }

    public Dashboard dashboard() {
        LocalDate today = LocalDate.now(clock);
        LocalDateTime now = LocalDateTime.now(clock);
        long inMaintenance = aircraft.findAll().stream()
                .filter(a -> maintenance.existsOverlap(a.getId(), now, now.plusMinutes(1), MaintenanceStatus.ACTIVE, null)).count();
        List<UtilizationRow> util = utilization(today.minusDays(29), today);
        double avgUtil = util.isEmpty() ? 0 : round(util.stream().mapToDouble(UtilizationRow::utilization).average().orElse(0));
        BigDecimal revenue = revenue(today.withDayOfMonth(1), today).stream().map(RevenueRow::amount).reduce(BigDecimal.ZERO, BigDecimal::add);
        return new Dashboard(aircraft.count(),
                aircraft.countByStatus(AircraftStatus.ACTIVE), aircraft.countByStatus(AircraftStatus.GROUNDED),
                aircraft.countByStatus(AircraftStatus.RETIRED), inMaintenance,
                bookings.findDeparting(today.atStartOfDay(), today.plusDays(1).atStartOfDay(), BookingStatus.CONFIRMED).size(),
                bookings.countByStatus(BookingStatus.IN_FLIGHT),
                bookings.countByStatus(BookingStatus.CONFIRMED),
                bookings.countByStatus(BookingStatus.PENDING_PAYMENT),
                maintenance.countByStatus(MaintenanceStatus.SCHEDULED) + maintenance.countByStatus(MaintenanceStatus.IN_PROGRESS),
                avgUtil, revenue);
    }

    /** Booking summary: count of bookings in each status. */
    public List<StatusCount> bookingSummary() {
        return Arrays.stream(BookingStatus.values()).map(s -> new StatusCount(s, bookings.countByStatus(s))).toList();
    }

    /**
     * Aircraft utilization: booked flight hours of sold or flown bookings departing in [from, to], against
     * {@value #OPERATING_HOURS_PER_DAY} operating hours a day, plus the revenue received for those bookings.
     */
    public List<UtilizationRow> utilization(LocalDate from, LocalDate to) {
        checkRange(from, to);
        long days = to.toEpochDay() - from.toEpochDay() + 1;
        long available = days * OPERATING_HOURS_PER_DAY;
        Map<Long, List<Booking>> byAircraft = bookings.findOverlappingRange(from.atStartOfDay(), to.plusDays(1).atStartOfDay(), FLOWN_OR_SOLD)
                .stream().filter(b -> !b.getDepartureTime().toLocalDate().isBefore(from))
                .collect(Collectors.groupingBy(b -> b.getAircraft().getId()));
        return aircraft.findAllByOrderByRegistration().stream()
                .filter(a -> a.getStatus() != AircraftStatus.RETIRED || byAircraft.containsKey(a.getId()))
                .map(a -> {
                    List<Booking> bs = byAircraft.getOrDefault(a.getId(), List.of());
                    long hours = bs.stream().mapToLong(Booking::getHours).sum();
                    BigDecimal revenue = bs.stream().map(b -> payments.sumByBookingAndStatus(b.getId(), PaymentStatus.SUCCESS))
                            .reduce(BigDecimal.ZERO, BigDecimal::add);
                    return new UtilizationRow(a.getId(), a.getRegistration(), a.getModel(), bs.size(), hours, available,
                            round(100.0 * hours / available), revenue);
                }).toList();
    }

    public List<RevenueRow> revenue(LocalDate from, LocalDate to) {
        checkRange(from, to);
        ZoneId zone = clock.getZone();
        Map<LocalDate, List<Payment>> byDay = successfulBetween(from, to).stream()
                .collect(Collectors.groupingBy(p -> LocalDate.ofInstant(p.getCreatedAt(), zone)));
        List<RevenueRow> out = new ArrayList<>();
        for (LocalDate d = from; !d.isAfter(to); d = d.plusDays(1)) {
            List<Payment> ps = byDay.getOrDefault(d, List.of());
            out.add(new RevenueRow(d, ps.size(), ps.stream().map(Payment::getAmount).reduce(BigDecimal.ZERO, BigDecimal::add)));
        }
        return out;
    }

    /** Payment transactions of every status in [from, to], newest first. */
    public List<TransactionRow> transactions(LocalDate from, LocalDate to) {
        checkRange(from, to);
        ZoneId zone = clock.getZone();
        Instant start = from.atStartOfDay(zone).toInstant();
        Instant end = to.plusDays(1).atStartOfDay(zone).toInstant();
        return payments.findAllByOrderByCreatedAtDesc().stream()
                .filter(p -> !p.getCreatedAt().isBefore(start) && p.getCreatedAt().isBefore(end))
                .map(p -> new TransactionRow(p.getId(), p.getBooking().getBookingRef(), p.getBooking().getCustomer().getFullName(),
                        p.getAmount(), p.getMethod(), p.getStatus(), p.getTransactionId(), p.getCreatedAt()))
                .toList();
    }

    public List<MaintenanceView> maintenanceSchedule() {
        return maintenance.findAllByOrderByStartTimeDesc().stream().map(MaintenanceView::of).toList();
    }

    private List<Payment> successfulBetween(LocalDate from, LocalDate to) {
        ZoneId zone = clock.getZone();
        return payments.findByStatusBetween(PaymentStatus.SUCCESS, from.atStartOfDay(zone).toInstant(), to.plusDays(1).atStartOfDay(zone).toInstant());
    }

    private LocalDate[] range(LocalDate from, LocalDate to) {
        LocalDate t = to == null ? LocalDate.now(clock) : to;
        LocalDate f = from == null ? t.minusDays(29) : from;
        return new LocalDate[]{f, t};
    }

    private void checkRange(LocalDate from, LocalDate to) {
        if (from == null || to == null || to.isBefore(from)) throw ApiException.badRequest("Give a valid date range (from <= to)");
        if (to.toEpochDay() - from.toEpochDay() > MAX_RANGE_DAYS) throw ApiException.badRequest("Date range can be at most one year");
    }

    private static double round(double v) { return Math.round(v * 10) / 10.0; }

    // ---- CSV export ----

    public String csv(String type, LocalDate from, LocalDate to) {
        LocalDate[] r = range(from, to);
        StringBuilder sb = new StringBuilder();
        switch (type) {
            case "bookings" -> {
                sb.append("booking_ref,customer,email,aircraft,origin,destination,departure,arrival,hours,passengers,status,flight_charges\n");
                bookings.findAllByOrderByCreatedAtDesc().forEach(b -> sb.append(String.join(",",
                        b.getBookingRef(), cell(b.getCustomer().getFullName()), cell(b.getCustomer().getEmail()), b.getAircraft().getRegistration(),
                        cell(b.getOrigin()), cell(b.getDestination()), b.getDepartureTime().toString(), b.getArrivalTime().toString(),
                        String.valueOf(b.getHours()), String.valueOf(b.getPassengers()), b.getStatus().name(),
                        b.getFlightCharges().toPlainString())).append('\n'));
            }
            case "utilization" -> {
                sb.append("registration,model,flights,booked_hours,available_hours,utilization_percent,revenue\n");
                utilization(r[0], r[1]).forEach(u -> sb.append(String.join(",", u.registration(), cell(u.model()), String.valueOf(u.flights()),
                        String.valueOf(u.bookedHours()), String.valueOf(u.availableHours()), String.valueOf(u.utilization()),
                        u.revenue().toPlainString())).append('\n'));
            }
            case "transactions" -> {
                sb.append("payment_id,booking_ref,customer,amount,method,status,transaction_id,created_at\n");
                transactions(r[0], r[1]).forEach(t -> sb.append(String.join(",", String.valueOf(t.id()), t.bookingRef(), cell(t.customer()),
                        t.amount().toPlainString(), t.method().name(), t.status().name(), t.transactionId() == null ? "" : t.transactionId(),
                        t.createdAt().toString())).append('\n'));
            }
            case "maintenance" -> {
                sb.append("id,registration,type,title,start,end,status,engineer,notes\n");
                maintenanceSchedule().forEach(m -> sb.append(String.join(",", String.valueOf(m.id()), m.aircraft().registration(), m.type().name(),
                        cell(m.title()), m.startTime().toString(), m.endTime().toString(), m.status().name(),
                        m.engineer() == null ? "" : cell(m.engineer().fullName()), cell(m.notes()))).append('\n'));
            }
            default -> throw ApiException.notFound("Report " + type);
        }
        return sb.toString();
    }

    /** Quotes a CSV cell and neutralises spreadsheet formula injection. */
    static String cell(String v) {
        if (v == null) return "";
        String s = v;
        if (!s.isEmpty() && "=+-@".indexOf(s.charAt(0)) >= 0) s = "'" + s;
        return "\"" + s.replace("\"", "\"\"") + "\"";
    }
}
