package com.airplane;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import static org.hamcrest.Matchers.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class AuthAndAccessTests extends ApiTestBase {

    @Test
    void customerCanRegisterAndSeeOwnProfile() throws Exception {
        String body = body(post("/api/auth/register", null,
                "{\"fullName\":\"New Flyer\",\"email\":\"new.flyer@example.com\",\"password\":\"Secret@123\",\"phone\":\"9876543210\"}")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.user.role").value("CUSTOMER"))
                .andExpect(jsonPath("$.token").isNotEmpty()));
        String token = JsonPath.read(body, "$.token");
        get("/api/auth/me", token).andExpect(status().isOk()).andExpect(jsonPath("$.email").value("new.flyer@example.com"));
    }

    @Test
    void duplicateEmailIsRejected() throws Exception {
        post("/api/auth/register", null, "{\"fullName\":\"X\",\"email\":\"customer@airplane.com\",\"password\":\"Secret@123\"}")
                .andExpect(status().isConflict());
    }

    @Test
    void registrationValidatesInput() throws Exception {
        post("/api/auth/register", null, "{\"fullName\":\"\",\"email\":\"not-an-email\",\"password\":\"short\"}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fields.email").exists())
                .andExpect(jsonPath("$.fields.password").exists())
                .andExpect(jsonPath("$.fields.fullName").exists());
    }

    @Test
    void wrongPasswordIsUnauthorized() throws Exception {
        post("/api/auth/login", null, "{\"email\":\"admin@airplane.com\",\"password\":\"wrong-password\"}")
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value("Invalid email or password"));
    }

    @Test
    void protectedEndpointsNeedAToken() throws Exception {
        get("/api/bookings/my", null).andExpect(status().isUnauthorized());
        get("/api/bookings/my", "garbage.token.value").andExpect(status().isUnauthorized());
        get("/api/maintenance", null).andExpect(status().isUnauthorized());
    }

    @Test
    void fleetAndAvailabilityArePublic() throws Exception {
        get("/api/aircraft", null).andExpect(status().isOk()).andExpect(jsonPath("$", hasSize(greaterThanOrEqualTo(8))));
        get("/api/aircraft/available?departure=" + slot(50, 10) + "&hours=3&passengers=9", null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].aircraft.seats", everyItem(greaterThanOrEqualTo(9))))
                .andExpect(jsonPath("$[*].aircraft.registration", not(hasItem("VT-AMH"))))   // grounded
                .andExpect(jsonPath("$[0].hours").value(3));
    }

    @Test
    void rolesAreEnforced() throws Exception {
        String customer = customer();
        get("/api/users", customer).andExpect(status().isForbidden());
        get("/api/bookings", customer).andExpect(status().isForbidden());
        get("/api/maintenance", customer).andExpect(status().isForbidden());
        get("/api/reports/dashboard", customer).andExpect(status().isForbidden());
        post("/api/aircraft", customer, "{\"registration\":\"VT-XYZ\",\"model\":\"M\",\"manufacturer\":\"X\",\"category\":\"LIGHT_JET\",\"seats\":6,"
                + "\"rangeKm\":3000,\"cruiseSpeedKmh\":700,\"hourlyRate\":150000,\"homeBase\":\"BOM\"}").andExpect(status().isForbidden());

        String eng = engineer();
        get("/api/maintenance", eng).andExpect(status().isOk());
        get("/api/reports/dashboard", eng).andExpect(status().isForbidden());
        post("/api/bookings", eng, bookingJson(aircraftId("VT-AMA"), slot(51, 10), 2, 2, "customer@airplane.com")).andExpect(status().isForbidden());

        String ops = ops();
        get("/api/reports/dashboard", ops).andExpect(status().isOk());
        get("/api/reports/utilization?from=" + TODAY.minusDays(7) + "&to=" + TODAY, ops).andExpect(status().isForbidden());
        get("/api/audit", admin()).andExpect(status().isOk()).andExpect(jsonPath("$[0].action").exists());
    }

    @Test
    void adminCanCreateAndDeactivateStaff() throws Exception {
        String admin = admin();
        Long id = id(body(post("/api/users", admin,
                "{\"fullName\":\"New Engineer\",\"email\":\"eng2@airplane.com\",\"password\":\"Engineer@1\",\"role\":\"ENGINEER\"}")
                .andExpect(status().isCreated())));
        login("eng2@airplane.com", "Engineer@1");
        patch("/api/users/" + id + "/active?value=false", admin, "{}").andExpect(status().isOk()).andExpect(jsonPath("$.active").value(false));
        post("/api/auth/login", null, "{\"email\":\"eng2@airplane.com\",\"password\":\"Engineer@1\"}").andExpect(status().isForbidden());
    }
}
