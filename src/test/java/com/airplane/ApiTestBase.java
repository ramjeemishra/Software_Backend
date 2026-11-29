package com.airplane;

import com.jayway.jsonpath.JsonPath;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.UUID;

import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * All test classes share one Spring context and one in-memory database, so each test books its own
 * aircraft and day to stay independent of the others.
 */
@SpringBootTest
@AutoConfigureMockMvc
abstract class ApiTestBase {
    static final String PW = "Airplane@123";
    static final ZoneId ZONE = ZoneId.of("Asia/Kolkata");
    static final LocalDate TODAY = LocalDate.now(ZONE);

    @Autowired MockMvc mvc;

    String login(String email) throws Exception { return login(email, PW); }

    String login(String email, String password) throws Exception {
        String body = post("/api/auth/login", null, "{\"email\":\"" + email + "\",\"password\":\"" + password + "\"}")
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return JsonPath.read(body, "$.token");
    }

    String admin() throws Exception { return login("admin@airplane.com"); }
    String ops() throws Exception { return login("ops@airplane.com"); }
    String engineer() throws Exception { return login("engineer@airplane.com"); }
    String customer() throws Exception { return login("customer@airplane.com"); }

    ResultActions get(String url, String token) throws Exception {
        var req = MockMvcRequestBuilders.get(url);
        if (token != null) req.header("Authorization", "Bearer " + token);
        return mvc.perform(req);
    }

    ResultActions post(String url, String token, String json) throws Exception {
        var req = MockMvcRequestBuilders.post(url).contentType(MediaType.APPLICATION_JSON).content(json == null ? "{}" : json);
        if (token != null) req.header("Authorization", "Bearer " + token);
        return mvc.perform(req);
    }

    ResultActions patch(String url, String token, String json) throws Exception {
        var req = MockMvcRequestBuilders.patch(url).contentType(MediaType.APPLICATION_JSON).content(json);
        if (token != null) req.header("Authorization", "Bearer " + token);
        return mvc.perform(req);
    }

    static String body(ResultActions r) throws Exception { return r.andReturn().getResponse().getContentAsString(); }

    static Long id(String json) { return ((Number) JsonPath.read(json, "$.id")).longValue(); }

    Long aircraftId(String registration) throws Exception {
        List<Number> ids = JsonPath.read(body(get("/api/aircraft", null)), "$[?(@.registration == '" + registration + "')].id");
        return ids.get(0).longValue();
    }

    Long bookingIdByRef(String ref) throws Exception {
        List<Number> ids = JsonPath.read(body(get("/api/bookings", ops())), "$[?(@.bookingRef == '" + ref + "')].id");
        return ids.get(0).longValue();
    }

    /** A departure on day {@code daysAhead} at the given hour. */
    static LocalDateTime slot(int daysAhead, int hour) { return TODAY.plusDays(daysAhead).atTime(hour, 0); }

    String bookingJson(Long aircraftId, LocalDateTime departure, int hours, int passengers, String customerEmail) {
        return "{\"aircraftId\":" + aircraftId + ",\"origin\":\"Mumbai (BOM)\",\"destination\":\"Delhi (DEL)\",\"departureTime\":\""
                + departure + "\",\"hours\":" + hours + ",\"passengers\":" + passengers
                + (customerEmail == null ? "" : ",\"customerEmail\":\"" + customerEmail + "\"") + "}";
    }

    /** Creates a booking and returns its id. */
    Long book(String token, Long aircraftId, LocalDateTime departure, int hours, String customerEmail) throws Exception {
        return id(body(post("/api/bookings", token, bookingJson(aircraftId, departure, hours, 2, customerEmail))
                .andExpect(status().isCreated())));
    }

    String payJson(Long bookingId, String method, boolean fail) { return payJson(bookingId, method, fail, UUID.randomUUID().toString()); }

    String payJson(Long bookingId, String method, boolean fail, String key) {
        return "{\"bookingId\":" + bookingId + ",\"method\":\"" + method + "\",\"idempotencyKey\":\"" + key
                + "\",\"simulateFailure\":" + fail + "}";
    }

    String maintenanceJson(Long aircraftId, String type, LocalDateTime start, LocalDateTime end, Long engineerId) {
        return "{\"aircraftId\":" + aircraftId + ",\"type\":\"" + type + "\",\"title\":\"Test " + type.toLowerCase() + "\",\"startTime\":\""
                + start + "\",\"endTime\":\"" + end + "\"" + (engineerId == null ? "" : ",\"engineerId\":" + engineerId) + "}";
    }
}
