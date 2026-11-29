package com.airplane.web;

import com.airplane.dto.Requests;
import com.airplane.dto.Views.*;
import com.airplane.model.BookingStatus;
import com.airplane.security.CurrentUser;
import com.airplane.service.BillingService;
import com.airplane.service.BookingService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import java.util.List;

@RestController
@RequestMapping("/api")
public class BookingController {
    private final BookingService bookings;
    private final BillingService billing;

    public BookingController(BookingService bookings, BillingService billing) {
        this.bookings = bookings;
        this.billing = billing;
    }

    @PostMapping("/bookings")
    @PreAuthorize("hasAnyRole('CUSTOMER','OPERATIONS','ADMIN')")
    @ResponseStatus(HttpStatus.CREATED)
    public BookingView create(@Valid @RequestBody Requests.CreateBooking req, @AuthenticationPrincipal CurrentUser me) {
        return bookings.create(req, me);
    }

    @GetMapping("/bookings/my")
    public List<BookingView> mine(@AuthenticationPrincipal CurrentUser me) { return bookings.mine(me); }

    @GetMapping("/bookings")
    @PreAuthorize("hasAnyRole('ADMIN','OPERATIONS')")
    public List<BookingView> list(@RequestParam(required = false) BookingStatus status) { return bookings.list(status); }

    @GetMapping("/bookings/departures")
    @PreAuthorize("hasAnyRole('ADMIN','OPERATIONS')")
    public List<BookingView> departures() { return bookings.departuresToday(); }

    @GetMapping("/bookings/in-flight")
    @PreAuthorize("hasAnyRole('ADMIN','OPERATIONS')")
    public List<BookingView> inFlight() { return bookings.inFlight(); }

    @GetMapping("/bookings/{id}")
    @PreAuthorize("hasAnyRole('CUSTOMER','OPERATIONS','ADMIN')")
    public BookingView get(@PathVariable Long id, @AuthenticationPrincipal CurrentUser me) {
        return BookingView.of(bookings.getFor(id, me));
    }

    @PostMapping("/bookings/{id}/cancel")
    @PreAuthorize("hasAnyRole('CUSTOMER','OPERATIONS','ADMIN')")
    public BookingView cancel(@PathVariable Long id, @AuthenticationPrincipal CurrentUser me) { return bookings.cancel(id, me); }

    @PostMapping("/bookings/{id}/depart")
    @PreAuthorize("hasAnyRole('ADMIN','OPERATIONS')")
    public BookingView depart(@PathVariable Long id, @AuthenticationPrincipal CurrentUser me) { return bookings.startFlight(id, me); }

    @PostMapping("/bookings/{id}/complete")
    @PreAuthorize("hasAnyRole('ADMIN','OPERATIONS')")
    public BookingView complete(@PathVariable Long id, @AuthenticationPrincipal CurrentUser me) { return bookings.completeFlight(id, me); }

    @GetMapping("/bookings/{id}/invoice")
    @PreAuthorize("hasAnyRole('CUSTOMER','OPERATIONS','ADMIN')")
    public Invoice invoice(@PathVariable Long id, @AuthenticationPrincipal CurrentUser me) {
        return billing.invoice(bookings.getFor(id, me));
    }

    @PostMapping("/bookings/{id}/charges")
    @PreAuthorize("hasAnyRole('ADMIN','OPERATIONS')")
    @ResponseStatus(HttpStatus.CREATED)
    public ChargeView addCharge(@PathVariable Long id, @Valid @RequestBody Requests.AddCharge req, @AuthenticationPrincipal CurrentUser me) {
        return billing.addCharge(id, req, me);
    }

    @PostMapping("/payments")
    @PreAuthorize("hasAnyRole('CUSTOMER','OPERATIONS','ADMIN')")
    @ResponseStatus(HttpStatus.CREATED)
    public PaymentView pay(@Valid @RequestBody Requests.MakePayment req, @AuthenticationPrincipal CurrentUser me) {
        return billing.pay(req, me);
    }

    @GetMapping("/payments")
    @PreAuthorize("hasRole('ADMIN')")
    public List<PaymentView> payments() { return billing.listAll(); }

    @PostMapping("/payments/{id}/refund")
    @PreAuthorize("hasRole('ADMIN')")
    public PaymentView refund(@PathVariable Long id, @AuthenticationPrincipal CurrentUser me) { return billing.refund(id, me); }
}
