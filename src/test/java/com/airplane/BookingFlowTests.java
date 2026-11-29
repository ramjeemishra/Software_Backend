package com.airplane;

import com.airplane.service.BookingService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.UUID;
import static org.hamcrest.Matchers.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class BookingFlowTests extends ApiTestBase {

    @Autowired JdbcTemplate jdbc;
    @Autowired BookingService bookingService;

    @Test
    void unpaidBookingExpiresAfterThirtyMinutes() throws Exception {
        String c = customer();
        Long stale = book(c, aircraftId("VT-AMD"), slot(60, 10), 2, null);
        Long fresh = book(c, aircraftId("VT-AMF"), slot(60, 10), 2, null);
        jdbc.update("update bookings set created_at = ? where id = ?", Timestamp.from(Instant.now().minus(31, ChronoUnit.MINUTES)), stale);

        bookingService.expireUnpaid();

        get("/api/bookings/" + stale, c).andExpect(jsonPath("$.status").value("CANCELLED"));
        get("/api/bookings/" + fresh, c).andExpect(jsonPath("$.status").value("PENDING_PAYMENT"));
        get("/api/notifications/my", c).andExpect(jsonPath("$[*].subject", hasItem(startsWith("Booking expired"))));
        book(c, aircraftId("VT-AMD"), slot(60, 10), 2, null);   // the released slot can be booked again
    }

    @Test
    void overlappingBookingIncludingTurnaroundIsRejected() throws Exception {
        String c = customer();
        Long amf = aircraftId("VT-AMF");
        book(c, amf, slot(61, 10), 4, null);                                        // 10:00-14:00
        post("/api/bookings", c, bookingJson(amf, slot(61, 12), 2, 2, null)).andExpect(status().isConflict());
        post("/api/bookings", c, bookingJson(amf, slot(61, 15), 2, 2, null))       // inside the 2 h turnaround
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message", containsString("turnaround")));
        post("/api/bookings", c, bookingJson(amf, slot(61, 8), 1, 2, null)).andExpect(status().isConflict());   // 08:00-09:00 ends < 2 h before
        book(c, amf, slot(61, 16), 2, null);                                        // exactly 2 h after arrival is fine
        book(c, aircraftId("VT-AME"), slot(61, 10), 2, null);                       // another aircraft at the same time is fine
    }

    @Test
    void invalidSlotsAndCapacityAreRejected() throws Exception {
        String c = customer();
        Long ama = aircraftId("VT-AMA");
        LocalDateTime soon = LocalDateTime.now(ZONE).plusHours(1);
        post("/api/bookings", c, bookingJson(ama, soon, 2, 2, null)).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message", containsString("at least 2 hours")));
        post("/api/bookings", c, bookingJson(ama, slot(200, 10), 2, 2, null)).andExpect(status().isBadRequest());
        post("/api/bookings", c, bookingJson(ama, slot(63, 10), 0, 2, null)).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fields.hours").exists());
        post("/api/bookings", c, bookingJson(ama, slot(63, 10), 2, 9, null)).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message", containsString("at most 8 passengers")));
        post("/api/bookings", c, "{\"aircraftId\":" + ama + ",\"origin\":\"Goa\",\"destination\":\"goa\",\"departureTime\":\"" + slot(63, 10)
                + "\",\"hours\":2,\"passengers\":2}").andExpect(status().isBadRequest());
        post("/api/bookings", c, bookingJson(aircraftId("VT-AMH"), slot(63, 10), 2, 2, null)).andExpect(status().isConflict())
                .andExpect(jsonPath("$.message", containsString("grounded")));
    }

    @Test
    void paymentConfirmsBookingAndIsIdempotent() throws Exception {
        String c = customer();
        Long b = book(c, aircraftId("VT-AMA"), slot(62, 10), 2, null);
        get("/api/bookings/" + b + "/invoice", c)
                .andExpect(jsonPath("$.subtotal").value(190000.0))
                .andExpect(jsonPath("$.tax").value(34200.0))
                .andExpect(jsonPath("$.total").value(224200.0));

        post("/api/payments", c, payJson(b, "UPI", true)).andExpect(status().isCreated()).andExpect(jsonPath("$.status").value("FAILED"));
        get("/api/bookings/" + b, c).andExpect(jsonPath("$.status").value("PENDING_PAYMENT"));

        String key = UUID.randomUUID().toString();
        Long paymentId = id(body(post("/api/payments", c, payJson(b, "CARD", false, key))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.status").value("SUCCESS")).andExpect(jsonPath("$.amount").value(224200.0))));
        post("/api/payments", c, payJson(b, "CARD", false, key)).andExpect(jsonPath("$.id").value(paymentId));   // retried request
        post("/api/payments", c, payJson(b, "CARD", false)).andExpect(status().isBadRequest());                    // nothing left to pay
        get("/api/bookings/" + b + "/invoice", c).andExpect(jsonPath("$.balanceDue").value(0.0)).andExpect(jsonPath("$.payments", hasSize(2)));
        get("/api/bookings/" + b, c).andExpect(jsonPath("$.status").value("CONFIRMED"));
    }

    @Test
    void customersCannotPayCashOrSeeOthersBookings() throws Exception {
        String c = customer();
        Long b = book(c, aircraftId("VT-AMA"), slot(64, 10), 2, null);
        post("/api/payments", c, payJson(b, "CASH", false)).andExpect(status().isBadRequest());
        Long other = bookingIdByRef("AMS-DEMO02");   // belongs to anika@example.com
        get("/api/bookings/" + other, c).andExpect(status().isNotFound());
        get("/api/bookings/" + other + "/invoice", c).andExpect(status().isNotFound());
        post("/api/bookings/" + other + "/cancel", c, null).andExpect(status().isNotFound());
    }

    @Test
    void cancellationRefundsAndRespectsTheCutoff() throws Exception {
        String c = customer();
        Long b = book(c, aircraftId("VT-AMD"), slot(65, 10), 2, null);
        post("/api/payments", c, payJson(b, "CARD", false)).andExpect(status().isCreated());
        post("/api/bookings/" + b + "/cancel", c, null).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("CANCELLED"));
        get("/api/bookings/" + b + "/invoice", c).andExpect(jsonPath("$.payments[0].status").value("REFUNDED"));

        // a flight less than 24 hours away: customers must call operations
        Long soon = book(ops(), aircraftId("VT-AMF"), LocalDateTime.now(ZONE).plusHours(3).withSecond(0).withNano(0), 1, "customer@airplane.com");
        post("/api/bookings/" + soon + "/cancel", c, null).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message", containsString("24 hours")));
        post("/api/bookings/" + soon + "/cancel", ops(), null).andExpect(status().isOk());
    }

    @Test
    void fullFlightFromDepartureToPostFlightInspection() throws Exception {
        String ops = ops();
        Long b = bookingIdByRef("AMS-DEMO01");   // confirmed, departs today on VT-AMC
        post("/api/bookings/" + b + "/complete", ops, null).andExpect(status().isBadRequest());
        post("/api/bookings/" + b + "/depart", ops, null).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("IN_FLIGHT"));

        post("/api/bookings/" + b + "/charges", ops, "{\"description\":\"Extra waiting time\",\"amount\":15000}").andExpect(status().isCreated());
        get("/api/bookings/" + b + "/invoice", ops).andExpect(jsonPath("$.balanceDue").value(17700.0));
        post("/api/bookings/" + b + "/complete", ops, null).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message", containsString("Outstanding balance")));

        post("/api/payments", ops, payJson(b, "CASH", false)).andExpect(status().isCreated()).andExpect(jsonPath("$.amount").value(17700.0));
        post("/api/bookings/" + b + "/complete", ops, null).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("COMPLETED"));
        get("/api/maintenance?open=true", ops).andExpect(jsonPath("$[?(@.aircraft.registration == 'VT-AMC')].title",
                hasItem("Post-flight inspection after AMS-DEMO01")));

        Long future = bookingIdByRef("AMS-DEMO03");
        post("/api/bookings/" + future + "/depart", ops, null).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message", containsString("departs on")));
    }
}
