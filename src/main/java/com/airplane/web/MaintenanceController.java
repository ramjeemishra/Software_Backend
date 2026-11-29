package com.airplane.web;

import com.airplane.dto.Requests;
import com.airplane.dto.Views.MaintenanceView;
import com.airplane.security.CurrentUser;
import com.airplane.service.MaintenanceService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import java.util.List;

@RestController
@RequestMapping("/api/maintenance")
@PreAuthorize("hasAnyRole('ADMIN','OPERATIONS','ENGINEER')")
public class MaintenanceController {
    private final MaintenanceService maintenance;

    public MaintenanceController(MaintenanceService maintenance) { this.maintenance = maintenance; }

    @GetMapping
    public List<MaintenanceView> list(@RequestParam(defaultValue = "false") boolean open) { return maintenance.list(open); }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public MaintenanceView create(@Valid @RequestBody Requests.CreateMaintenance req, @AuthenticationPrincipal CurrentUser me) {
        return maintenance.create(req, me);
    }

    @PatchMapping("/{id}/assign")
    @PreAuthorize("hasAnyRole('ADMIN','OPERATIONS')")
    public MaintenanceView assign(@PathVariable Long id, @RequestBody Requests.AssignEngineer b, @AuthenticationPrincipal CurrentUser me) {
        return maintenance.assign(id, b.engineerId(), me);
    }

    @PatchMapping("/{id}/status")
    public MaintenanceView status(@PathVariable Long id, @Valid @RequestBody Requests.MaintenanceStatusBody b, @AuthenticationPrincipal CurrentUser me) {
        return maintenance.setStatus(id, b.status(), b.notes(), me);
    }
}
