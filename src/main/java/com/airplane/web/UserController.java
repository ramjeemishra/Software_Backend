package com.airplane.web;

import com.airplane.dto.Requests;
import com.airplane.dto.Views.AuditView;
import com.airplane.dto.Views.UserView;
import com.airplane.model.Role;
import com.airplane.repo.AuditLogRepository;
import com.airplane.security.CurrentUser;
import com.airplane.service.UserService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import java.util.List;

@RestController
@RequestMapping("/api")
public class UserController {
    private final UserService users;
    private final AuditLogRepository auditLogs;

    public UserController(UserService users, AuditLogRepository auditLogs) {
        this.users = users;
        this.auditLogs = auditLogs;
    }

    @GetMapping("/users")
    @PreAuthorize("hasAnyRole('ADMIN','OPERATIONS')")
    public List<UserView> list(@RequestParam(required = false) Role role) { return users.list(role); }

    @PostMapping("/users")
    @PreAuthorize("hasRole('ADMIN')")
    @ResponseStatus(HttpStatus.CREATED)
    public UserView create(@Valid @RequestBody Requests.CreateStaff req, @AuthenticationPrincipal CurrentUser me) {
        return users.create(req, me);
    }

    @PatchMapping("/users/{id}/active")
    @PreAuthorize("hasRole('ADMIN')")
    public UserView setActive(@PathVariable Long id, @RequestParam boolean value, @AuthenticationPrincipal CurrentUser me) {
        return users.setActive(id, value, me);
    }

    @GetMapping("/audit")
    @PreAuthorize("hasRole('ADMIN')")
    public List<AuditView> audit() { return auditLogs.findTop200ByOrderByCreatedAtDesc().stream().map(AuditView::of).toList(); }
}
