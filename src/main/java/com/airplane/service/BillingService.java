package com.airplane.service;

import com.airplane.dto.Requests;
import com.airplane.dto.Views.*;
import com.airplane.model.*;
import com.airplane.repo.BookingChargeRepository;
import com.airplane.repo.BookingRepository;
import com.airplane.repo.PaymentRepository;
import com.airplane.security.CurrentUser;
import com.airplane.web.ApiException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import java.util.UUID;

/** Invoices, extra charges and payments. The gateway is simulated; amounts are always computed on the server. */
@Service
public class BillingService {
    public static final BigDecimal TAX_RATE = AircraftService.TAX_RATE;

    private final PaymentRepository payments;
    private final BookingChargeRepository charges;
    private final BookingRepository bookings;
    private final NotificationService notify;
    private final AuditService audit;

    public BillingService(PaymentRepository payments, BookingChargeRepository charges, BookingRepository bookings,
                          NotificationService notify, AuditService audit) {
        this.payments = payments;
        this.charges = charges;
        this.bookings = bookings;
        this.notify = notify;
        this.audit = audit;
    }

    public Invoice invoice(Booking b) {
        List<ChargeView> extra = charges.findByBookingIdOrderByCreatedAt(b.getId()).stream().map(ChargeView::of).toList();
        BigDecimal subtotal = extra.stream().map(ChargeView::amount).reduce(b.getFlightCharges(), BigDecimal::add);
        BigDecimal tax = subtotal.multiply(TAX_RATE).setScale(2, RoundingMode.HALF_UP);
        BigDecimal total = subtotal.add(tax).setScale(2, RoundingMode.HALF_UP);
        BigDecimal paid = payments.sumByBookingAndStatus(b.getId(), PaymentStatus.SUCCESS).setScale(2, RoundingMode.HALF_UP);
        BigDecimal balance = total.subtract(paid).max(BigDecimal.ZERO);
        List<PaymentView> history = payments.findByBookingIdOrderByCreatedAt(b.getId()).stream().map(PaymentView::of).toList();
        return new Invoice(BookingView.of(b), b.getFlightCharges(), extra, subtotal, TAX_RATE, tax, total, paid, balance, history);
    }

    /** Extra charges (catering, waiting time, ground handling) can be added to a confirmed or airborne flight. */
    @Transactional
    public ChargeView addCharge(Long bookingId, Requests.AddCharge req, CurrentUser me) {
        Booking b = bookings.findById(bookingId).orElseThrow(() -> ApiException.notFound("Booking"));
        if (b.getStatus() != BookingStatus.CONFIRMED && b.getStatus() != BookingStatus.IN_FLIGHT) {
            throw ApiException.badRequest("Charges can only be added to confirmed or in-flight bookings");
        }
        BookingCharge c = charges.save(new BookingCharge(b, req.description().trim(), req.amount()));
        audit.log(me.email(), "CHARGE_ADD", b.getBookingRef() + " " + c.getDescription() + " " + c.getAmount());
        return ChargeView.of(c);
    }

    /**
     * Pays the current balance. The idempotency key makes a retried or double-clicked request return the
     * first result instead of charging again (risk P1-02).
     */
    @Transactional
    public PaymentView pay(Requests.MakePayment req, CurrentUser me) {
        Booking b = bookings.findById(req.bookingId())
                .filter(x -> me.isStaff() || x.getCustomer().getId().equals(me.id()))
                .orElseThrow(() -> ApiException.notFound("Booking"));
        var existing = payments.findByIdempotencyKey(req.idempotencyKey());
        if (existing.isPresent()) {
            if (!existing.get().getBooking().getId().equals(b.getId())) throw ApiException.conflict("Idempotency key already used");
            return PaymentView.of(existing.get());
        }
        if (b.getStatus() == BookingStatus.CANCELLED || b.getStatus() == BookingStatus.COMPLETED) {
            throw ApiException.badRequest("This booking is " + b.getStatus().name().toLowerCase() + " and cannot be paid");
        }
        if (req.method() == PaymentMethod.CASH && !me.isStaff()) throw ApiException.badRequest("Cash payments are taken at the operations desk");
        BigDecimal due = invoice(b).balanceDue();
        if (due.signum() <= 0) throw ApiException.badRequest("Nothing is due on this booking");

        Payment p = new Payment();
        p.setBooking(b);
        p.setAmount(due);
        p.setMethod(req.method());
        p.setIdempotencyKey(req.idempotencyKey());
        if (req.failRequested()) {
            p.setStatus(PaymentStatus.FAILED);
        } else {
            p.setStatus(PaymentStatus.SUCCESS);
            p.setTransactionId("TXN-" + UUID.randomUUID().toString().substring(0, 12).toUpperCase());
            if (b.getStatus() == BookingStatus.PENDING_PAYMENT) b.setStatus(BookingStatus.CONFIRMED);
        }
        payments.save(p);
        audit.log(me.email(), "PAYMENT_" + p.getStatus(), b.getBookingRef() + " " + p.getMethod() + " " + p.getAmount());
        if (p.getStatus() == PaymentStatus.SUCCESS) {
            notify.send(b.getCustomer(), "Payment received for " + b.getBookingRef(),
                    "We received Rs. " + p.getAmount() + " (" + p.getTransactionId() + "). Your charter is confirmed.");
        }
        return PaymentView.of(p);
    }

    /** Marks every successful payment on the booking refunded. Returns how many were refunded. */
    @Transactional
    public int refundAll(Booking b) {
        int n = 0;
        for (Payment p : payments.findByBookingIdOrderByCreatedAt(b.getId())) {
            if (p.getStatus() == PaymentStatus.SUCCESS) {
                p.setStatus(PaymentStatus.REFUNDED);
                n++;
            }
        }
        return n;
    }

    @Transactional
    public PaymentView refund(Long paymentId, CurrentUser me) {
        Payment p = payments.findById(paymentId).orElseThrow(() -> ApiException.notFound("Payment"));
        if (p.getStatus() != PaymentStatus.SUCCESS) throw ApiException.badRequest("Only successful payments can be refunded");
        p.setStatus(PaymentStatus.REFUNDED);
        audit.log(me.email(), "PAYMENT_REFUND", p.getBooking().getBookingRef() + " " + p.getAmount());
        notify.send(p.getBooking().getCustomer(), "Refund issued", "A refund of Rs. " + p.getAmount() + " has been issued for " + p.getBooking().getBookingRef() + ".");
        return PaymentView.of(p);
    }

    public List<PaymentView> listAll() { return payments.findAllByOrderByCreatedAtDesc().stream().map(PaymentView::of).toList(); }
}
