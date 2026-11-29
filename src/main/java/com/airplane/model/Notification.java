package com.airplane.model;

import jakarta.persistence.*;
import java.time.Instant;

/** Email/SMS notification. Delivery is simulated: messages are stored and logged. */
@Entity
@Table(name = "notifications")
public class Notification {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false)
    private User recipient;

    @Column(nullable = false, length = 10)
    private String channel;

    @Column(nullable = false, length = 150)
    private String subject;

    @Column(nullable = false, length = 1000)
    private String message;

    private Instant createdAt = Instant.now();

    public Notification() {}

    public Notification(User recipient, String channel, String subject, String message) {
        this.recipient = recipient;
        this.channel = channel;
        this.subject = subject;
        this.message = message;
    }

    public Long getId() { return id; }
    public User getRecipient() { return recipient; }
    public String getChannel() { return channel; }
    public String getSubject() { return subject; }
    public String getMessage() { return message; }
    public Instant getCreatedAt() { return createdAt; }
}
