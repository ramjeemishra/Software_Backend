package com.airplane.web;

import com.airplane.dto.Requests;
import com.airplane.dto.Views.*;
import com.airplane.model.AircraftCategory;
import com.airplane.security.CurrentUser;
import com.airplane.service.AircraftService;
import com.airplane.service.MaintenanceService;
import jakarta.validation.Valid;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import java.time.LocalDateTime;
import java.util.List;

@RestController
@RequestMapping("/api/aircraft")
public class AircraftController {
    private final AircraftService aircraft;
    private final MaintenanceService maintenance;

    public AircraftController(AircraftService aircraft, MaintenanceService maintenance) {
        this.aircraft = aircraft;
        this.maintenance = maintenance;
    }

    /** Public: the fleet list shown on the home page. */
    @GetMapping
    public List<AircraftView> list() { return aircraft.list(); }

    @GetMapping("/{id}")
    public AircraftView get(@PathVariable Long id) { return AircraftView.of(aircraft.get(id)); }

    /** Public: aircraft free for a slot, with the quoted price. */
    @GetMapping("/available")
    public List<AvailableAircraft> available(@RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime departure,
                                             @RequestParam int hours,
                                             @RequestParam(defaultValue = "1") int passengers,
                                             @RequestParam(required = false) AircraftCategory category) {
        return aircraft.available(departure, hours, passengers, category);
    }

    @PostMapping
    @PreAuthorize("hasRole('ADMIN')")
    @ResponseStatus(HttpStatus.CREATED)
    public AircraftView create(@Valid @RequestBody Requests.AircraftBody b, @AuthenticationPrincipal CurrentUser me) { return aircraft.create(b, me); }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public AircraftView update(@PathVariable Long id, @Valid @RequestBody Requests.AircraftBody b, @AuthenticationPrincipal CurrentUser me) {
        return aircraft.update(id, b, me);
    }

    @PatchMapping("/{id}/status")
    @PreAuthorize("hasAnyRole('ADMIN','OPERATIONS','ENGINEER')")
    public AircraftView status(@PathVariable Long id, @Valid @RequestBody Requests.AircraftStatusBody b, @AuthenticationPrincipal CurrentUser me) {
        if (me.role() == com.airplane.model.Role.ENGINEER && b.status() == com.airplane.model.AircraftStatus.RETIRED) {
            throw ApiException.forbidden("Only an administrator can retire an aircraft");
        }
        return aircraft.setStatus(id, b.status(), me);
    }

    @GetMapping("/{id}/maintenance")
    @PreAuthorize("hasAnyRole('ADMIN','OPERATIONS','ENGINEER')")
    public List<MaintenanceView> maintenance(@PathVariable Long id) { return maintenance.forAircraft(id); }
}
