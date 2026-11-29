package com.airplane.service;

import com.airplane.model.Notification;
import com.airplane.model.User;
import com.airplane.repo.NotificationRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/**
 * Sends customer notifications. Delivery is simulated: each message is stored (so the customer can read it
 * in the app) and written to the log. A real email/SMS provider would plug in here.
 */
@Service
public class NotificationService {
    private static final Logger log = LoggerFactory.getLogger(NotificationService.class);
    private final NotificationRepository repo;

    public NotificationService(NotificationRepository repo) { this.repo = repo; }

    public void send(User to, String subject, String message) {
        repo.save(new Notification(to, "EMAIL", subject, message));
        log.info("[EMAIL to {}] {} - {}", to.getEmail(), subject, message);
    }
}
