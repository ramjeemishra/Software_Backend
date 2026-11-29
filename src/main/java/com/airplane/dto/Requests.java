package com.airplane.dto;

import com.airplane.model.*;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.time.LocalDateTime;

/** Request bodies accepted by the API. */
public final class Requests {
    private Requests() {}

    public record Register(
            @NotBlank @Size(max = 100) String fullName,
            @NotBlank @Email @Size(max = 120) String email,
            @NotBlank @Size(min = 8, max = 64) String password,
            @Pattern(regexp = "^[0-9+\\- ]{7,20}$", message = "must be a valid phone number") String phone) {}

    public record Login(@NotBlank @Email String email, @NotBlank String password) {}

    public record CreateStaff(
            @NotBlank @Size(max = 100) String fullName,
            @NotBlank @Email String email,
            @NotBlank @Size(min = 8, max = 64) String password,
            String phone,
            @NotNull Role role) {}

    public record AircraftBody(
            @NotBlank @Pattern(regexp = "^[A-Z]{1,2}-[A-Z0-9]{3,5}$", message = "must look like VT-ABC") String registration,
            @NotBlank @Size(max = 80) String model,
            @NotBlank @Size(max = 60) String manufacturer,
            @NotNull AircraftCategory category,
            @Min(1) @Max(400) int seats,
            @Min(100) @Max(20000) int rangeKm,
            @Min(100) @Max(1100) int cruiseSpeedKmh,
            @NotNull @DecimalMin("1000.00") BigDecimal hourlyRate,
            @NotBlank @Pattern(regexp = "^[A-Z]{3}$", message = "must be a 3-letter airport code") String homeBase,
            @Size(max = 500) String description) {}

    public record AircraftStatusBody(@NotNull AircraftStatus status) {}

    public record CreateBooking(
            @NotNull Long aircraftId,
            @NotBlank @Size(max = 60) String origin,
            @NotBlank @Size(max = 60) String destination,
            @NotNull LocalDateTime departureTime,
            @Min(1) @Max(72) int hours,
            @Min(1) @Max(400) int passengers,
            @Size(max = 500) String specialRequests,
            /** Staff only: book on behalf of an existing customer account. */
            @Email String customerEmail) {}

    public record AddCharge(@NotBlank @Size(max = 120) String description, @NotNull @DecimalMin("1.00") BigDecimal amount) {}

    public record MakePayment(
            @NotNull Long bookingId,
            @NotNull PaymentMethod method,
            @NotBlank @Size(min = 8, max = 64) String idempotencyKey,
            /** Demo switch: lets testers see the failed-payment path without a real gateway. */
            Boolean simulateFailure) {
        public boolean failRequested() { return Boolean.TRUE.equals(simulateFailure); }
    }

    public record CreateMaintenance(
            @NotNull Long aircraftId,
            @NotNull MaintenanceType type,
            @NotBlank @Size(max = 120) String title,
            @Size(max = 500) String notes,
            @NotNull LocalDateTime startTime,
            @NotNull LocalDateTime endTime,
            Long engineerId) {}

    public record MaintenanceStatusBody(@NotNull MaintenanceStatus status, @Size(max = 500) String notes) {}

    public record AssignEngineer(Long engineerId) {}
}
