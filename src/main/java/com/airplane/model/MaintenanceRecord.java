package com.airplane.model;

import jakarta.persistence.*;
import java.time.Instant;
import java.time.LocalDateTime;

/** A maintenance window [startTime, endTime) during which the aircraft cannot fly. */
@Entity
@Table(name = "maintenance_records", indexes = @Index(columnList = "aircraft_id,startTime,endTime"))
public class MaintenanceRecord {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false)
    private Aircraft aircraft;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private MaintenanceType type;

    @Column(nullable = false, length = 120)
    private String title;

    @Column(length = 500)
    private String notes;

    @Column(nullable = false)
    private LocalDateTime startTime;

    @Column(nullable = false)
    private LocalDateTime endTime;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private MaintenanceStatus status = MaintenanceStatus.SCHEDULED;

    @ManyToOne
    private User engineer;

    private Instant createdAt = Instant.now();
    private Instant completedAt;

    public MaintenanceRecord() {}

    public MaintenanceRecord(Aircraft aircraft, MaintenanceType type, String title, LocalDateTime startTime, LocalDateTime endTime) {
        this.aircraft = aircraft;
        this.type = type;
        this.title = title;
        this.startTime = startTime;
        this.endTime = endTime;
    }

    public Long getId() { return id; }
    public Aircraft getAircraft() { return aircraft; }
    public MaintenanceType getType() { return type; }
    public void setType(MaintenanceType type) { this.type = type; }
    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }
    public String getNotes() { return notes; }
    public void setNotes(String notes) { this.notes = notes; }
    public LocalDateTime getStartTime() { return startTime; }
    public void setStartTime(LocalDateTime startTime) { this.startTime = startTime; }
    public LocalDateTime getEndTime() { return endTime; }
    public void setEndTime(LocalDateTime endTime) { this.endTime = endTime; }
    public MaintenanceStatus getStatus() { return status; }
    public void setStatus(MaintenanceStatus status) { this.status = status; }
    public User getEngineer() { return engineer; }
    public void setEngineer(User engineer) { this.engineer = engineer; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getCompletedAt() { return completedAt; }
    public void setCompletedAt(Instant completedAt) { this.completedAt = completedAt; }
}
