package com.airplane.dto;

import com.airplane.model.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/** Response shapes returned by the API. Entities are never serialised directly. */
public final class Views {
    private Views() {}

    public record UserView(Long id, String fullName, String email, String phone, Role role, boolean active, Instant createdAt) {
        public static UserView of(User u) {
            return new UserView(u.getId(), u.getFullName(), u.getEmail(), u.getPhone(), u.getRole(), u.isActive(), u.getCreatedAt());
        }
    }

    public record AuthResponse(String token, UserView user) {}

    public record AircraftView(Long id, String registration, String model, String manufacturer, AircraftCategory category,
                               int seats, int rangeKm, int cruiseSpeedKmh, BigDecimal hourlyRate, String homeBase,
                               AircraftStatus status, String description) {
        public static AircraftView of(Aircraft a) {
            return new AircraftView(a.getId(), a.getRegistration(), a.getModel(), a.getManufacturer(), a.getCategory(),
                    a.getSeats(), a.getRangeKm(), a.getCruiseSpeedKmh(), a.getHourlyRate(), a.getHomeBase(),
                    a.getStatus(), a.getDescription());
        }
    }

    /** Search result: an aircraft free for the requested slot, with the quoted charter price. */
    public record AvailableAircraft(AircraftView aircraft, int hours, BigDecimal flightCharges, BigDecimal tax, BigDecimal total) {}

    public record BookingView(Long id, String bookingRef, UserView customer, AircraftView aircraft, String origin, String destination,
                              LocalDateTime departureTime, LocalDateTime arrivalTime, int hours, int passengers,
                              BookingStatus status, BigDecimal flightCharges, String specialRequests,
                              Instant createdAt, Instant departedAt, Instant completedAt) {
        public static BookingView of(Booking b) {
            return new BookingView(b.getId(), b.getBookingRef(), UserView.of(b.getCustomer()), AircraftView.of(b.getAircraft()),
                    b.getOrigin(), b.getDestination(), b.getDepartureTime(), b.getArrivalTime(), b.getHours(), b.getPassengers(),
                    b.getStatus(), b.getFlightCharges(), b.getSpecialRequests(), b.getCreatedAt(), b.getDepartedAt(), b.getCompletedAt());
        }
    }

    public record ChargeView(Long id, String description, BigDecimal amount, Instant createdAt) {
        public static ChargeView of(BookingCharge c) {
            return new ChargeView(c.getId(), c.getDescription(), c.getAmount(), c.getCreatedAt());
        }
    }

    public record PaymentView(Long id, Long bookingId, String bookingRef, BigDecimal amount, PaymentMethod method,
                              PaymentStatus status, String transactionId, Instant createdAt) {
        public static PaymentView of(Payment p) {
            return new PaymentView(p.getId(), p.getBooking().getId(), p.getBooking().getBookingRef(), p.getAmount(),
                    p.getMethod(), p.getStatus(), p.getTransactionId(), p.getCreatedAt());
        }
    }

    public record Invoice(BookingView booking, BigDecimal flightCharges, List<ChargeView> extraCharges,
                          BigDecimal subtotal, BigDecimal taxRate, BigDecimal tax, BigDecimal total,
                          BigDecimal paid, BigDecimal balanceDue, List<PaymentView> payments) {}

    public record MaintenanceView(Long id, AircraftView aircraft, MaintenanceType type, String title, String notes,
                                  LocalDateTime startTime, LocalDateTime endTime, MaintenanceStatus status,
                                  UserView engineer, Instant createdAt, Instant completedAt) {
        public static MaintenanceView of(MaintenanceRecord m) {
            return new MaintenanceView(m.getId(), AircraftView.of(m.getAircraft()), m.getType(), m.getTitle(), m.getNotes(),
                    m.getStartTime(), m.getEndTime(), m.getStatus(), m.getEngineer() == null ? null : UserView.of(m.getEngineer()),
                    m.getCreatedAt(), m.getCompletedAt());
        }
    }

    public record NotificationView(Long id, String channel, String subject, String message, Instant createdAt) {
        public static NotificationView of(Notification n) {
            return new NotificationView(n.getId(), n.getChannel(), n.getSubject(), n.getMessage(), n.getCreatedAt());
        }
    }

    public record AuditView(Long id, String actor, String action, String details, Instant createdAt) {
        public static AuditView of(AuditLog a) {
            return new AuditView(a.getId(), a.getActor(), a.getAction(), a.getDetails(), a.getCreatedAt());
        }
    }

    public record Dashboard(long totalAircraft, long active, long grounded, long retired, long inMaintenanceNow,
                            long departuresToday, long inFlight, long upcomingConfirmed, long pendingPayments,
                            long openMaintenance, double utilizationLast30Days, BigDecimal revenueThisMonth) {}

    public record StatusCount(BookingStatus status, long count) {}
    public record UtilizationRow(Long aircraftId, String registration, String model, long flights, long bookedHours,
                                 long availableHours, double utilization, BigDecimal revenue) {}
    public record RevenueRow(LocalDate date, long payments, BigDecimal amount) {}
    public record TransactionRow(Long id, String bookingRef, String customer, BigDecimal amount, PaymentMethod method,
                                 PaymentStatus status, String transactionId, Instant createdAt) {}
}
