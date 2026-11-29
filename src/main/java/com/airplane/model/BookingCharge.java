package com.airplane.model;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;

/** Extra charge added by operations, e.g. catering, extra ground handling or waiting time. */
@Entity
@Table(name = "booking_charges")
public class BookingCharge {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false)
    private Booking booking;

    @Column(nullable = false, length = 120)
    private String description;

    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal amount;

    private Instant createdAt = Instant.now();

    public BookingCharge() {}

    public BookingCharge(Booking booking, String description, BigDecimal amount) {
        this.booking = booking;
        this.description = description;
        this.amount = amount;
    }

    public Long getId() { return id; }
    public Booking getBooking() { return booking; }
    public String getDescription() { return description; }
    public BigDecimal getAmount() { return amount; }
    public Instant getCreatedAt() { return createdAt; }
}
