package com.airplane.model;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;

@Entity
@Table(name = "aircraft")
public class Aircraft {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** Civil registration, e.g. VT-JCA. */
    @Column(nullable = false, unique = true, length = 10)
    private String registration;

    @Column(nullable = false, length = 80)
    private String model;

    @Column(nullable = false, length = 60)
    private String manufacturer;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private AircraftCategory category;

    private int seats;
    private int rangeKm;
    private int cruiseSpeedKmh;

    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal hourlyRate;

    /** IATA code of the home airport, e.g. BOM. */
    @Column(nullable = false, length = 4)
    private String homeBase;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 12)
    private AircraftStatus status = AircraftStatus.ACTIVE;

    @Column(length = 500)
    private String description;

    private Instant createdAt = Instant.now();

    public Aircraft() {}

    public Aircraft(String registration, String model, String manufacturer, AircraftCategory category, int seats,
                    int rangeKm, int cruiseSpeedKmh, BigDecimal hourlyRate, String homeBase, String description) {
        this.registration = registration;
        this.model = model;
        this.manufacturer = manufacturer;
        this.category = category;
        this.seats = seats;
        this.rangeKm = rangeKm;
        this.cruiseSpeedKmh = cruiseSpeedKmh;
        this.hourlyRate = hourlyRate;
        this.homeBase = homeBase;
        this.description = description;
    }

    public Long getId() { return id; }
    public String getRegistration() { return registration; }
    public void setRegistration(String registration) { this.registration = registration; }
    public String getModel() { return model; }
    public void setModel(String model) { this.model = model; }
    public String getManufacturer() { return manufacturer; }
    public void setManufacturer(String manufacturer) { this.manufacturer = manufacturer; }
    public AircraftCategory getCategory() { return category; }
    public void setCategory(AircraftCategory category) { this.category = category; }
    public int getSeats() { return seats; }
    public void setSeats(int seats) { this.seats = seats; }
    public int getRangeKm() { return rangeKm; }
    public void setRangeKm(int rangeKm) { this.rangeKm = rangeKm; }
    public int getCruiseSpeedKmh() { return cruiseSpeedKmh; }
    public void setCruiseSpeedKmh(int cruiseSpeedKmh) { this.cruiseSpeedKmh = cruiseSpeedKmh; }
    public BigDecimal getHourlyRate() { return hourlyRate; }
    public void setHourlyRate(BigDecimal hourlyRate) { this.hourlyRate = hourlyRate; }
    public String getHomeBase() { return homeBase; }
    public void setHomeBase(String homeBase) { this.homeBase = homeBase; }
    public AircraftStatus getStatus() { return status; }
    public void setStatus(AircraftStatus status) { this.status = status; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    public Instant getCreatedAt() { return createdAt; }
}
