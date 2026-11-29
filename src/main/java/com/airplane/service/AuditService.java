package com.airplane.service;

import com.airplane.model.AuditLog;
import com.airplane.repo.AuditLogRepository;
import org.springframework.stereotype.Service;

@Service
public class AuditService {
    private final AuditLogRepository repo;

    public AuditService(AuditLogRepository repo) { this.repo = repo; }

    public void log(String actor, String action, String details) {
        repo.save(new AuditLog(actor == null ? "system" : actor, action, details));
    }
}
