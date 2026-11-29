package com.airplane;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import java.util.List;
import static org.hamcrest.Matchers.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** Risk P1-03: availability must respect maintenance, and maintenance must not be placed over a sold flight. */
class MaintenanceTests extends ApiTestBase {

    Long engineerId() throws Exception {
        List<Number> ids = JsonPath.read(body(get("/api/users?role=ENGINEER", admin())), "$[?(@.email == 'engineer@airplane.com')].id");
        return ids.get(0).longValue();
    }

    @Test
    void maintenanceAndBookingsNeverOverlap() throws Exception {
        String ops = ops();
        String c = customer();
        Long amd = aircraftId("VT-AMD");
        post("/api/maintenance", ops, maintenanceJson(amd, "SCHEDULED_CHECK", slot(70, 8), slot(70, 18), null)).andExpect(status().isCreated());

        post("/api/bookings", c, bookingJson(amd, slot(70, 10), 2, 2, null)).andExpect(status().isConflict())
                .andExpect(jsonPath("$.message", containsString("maintenance")));
        get("/api/aircraft/available?departure=" + slot(70, 10) + "&hours=2", null)
                .andExpect(jsonPath("$[*].aircraft.registration", not(hasItem("VT-AMD"))))
                .andExpect(jsonPath("$[*].aircraft.registration", hasItem("VT-AMA")));

        book(c, amd, slot(71, 10), 2, null);
        post("/api/maintenance", ops, maintenanceJson(amd, "REPAIR", slot(71, 9), slot(71, 12), null)).andExpect(status().isConflict())
                .andExpect(jsonPath("$.message", containsString("booking")));
        post("/api/maintenance", ops, maintenanceJson(amd, "REPAIR", slot(71, 12), slot(71, 9), null)).andExpect(status().isBadRequest());
    }

    @Test
    void engineerWorksThroughAssignedJob() throws Exception {
        String ops = ops();
        String eng = engineer();
        Long job = id(body(post("/api/maintenance", ops, maintenanceJson(aircraftId("VT-AME"), "INSPECTION", slot(80, 8), slot(80, 12), engineerId()))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.engineer.email").value("engineer@airplane.com"))));

        patch("/api/maintenance/" + job + "/status", eng, "{\"status\":\"COMPLETED\"}").andExpect(status().isBadRequest());   // must start first
        patch("/api/maintenance/" + job + "/status", eng, "{\"status\":\"CANCELLED\"}").andExpect(status().isForbidden());
        patch("/api/maintenance/" + job + "/status", eng, "{\"status\":\"IN_PROGRESS\"}").andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("IN_PROGRESS"));
        patch("/api/maintenance/" + job + "/status", eng, "{\"status\":\"COMPLETED\",\"notes\":\"No defects found\"}").andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("COMPLETED"))
                .andExpect(jsonPath("$.notes").value("No defects found"))
                .andExpect(jsonPath("$.completedAt").isNotEmpty());
        // once the job is closed, the slot is free again
        book(customer(), aircraftId("VT-AME"), slot(80, 9), 2, null);
    }

    @Test
    void engineersCannotTouchOtherEngineersJobs() throws Exception {
        String admin = admin();
        Long other = id(body(post("/api/users", admin,
                "{\"fullName\":\"Second Engineer\",\"email\":\"eng3@airplane.com\",\"password\":\"Engineer@1\",\"role\":\"ENGINEER\"}")));
        Long job = id(body(post("/api/maintenance", ops(), maintenanceJson(aircraftId("VT-AMA"), "REPAIR", slot(81, 8), slot(81, 12), other))));
        patch("/api/maintenance/" + job + "/status", engineer(), "{\"status\":\"IN_PROGRESS\"}").andExpect(status().isForbidden());
        patch("/api/maintenance/" + job + "/assign", engineer(), "{\"engineerId\":" + engineerId() + "}").andExpect(status().isForbidden());
        patch("/api/maintenance/" + job + "/assign", ops(), "{\"engineerId\":" + engineerId() + "}").andExpect(status().isOk());
        patch("/api/maintenance/" + job + "/status", engineer(), "{\"status\":\"IN_PROGRESS\"}").andExpect(status().isOk());
    }

    @Test
    void fleetRulesForAdmins() throws Exception {
        String admin = admin();
        String json = "{\"registration\":\"VT-AMZ\",\"model\":\"Citation Latitude\",\"manufacturer\":\"Textron Aviation\",\"category\":\"MIDSIZE_JET\","
                + "\"seats\":9,\"rangeKm\":5000,\"cruiseSpeedKmh\":826,\"hourlyRate\":250000,\"homeBase\":\"MAA\"}";
        post("/api/aircraft", admin, json).andExpect(status().isCreated()).andExpect(jsonPath("$.status").value("ACTIVE"));
        post("/api/aircraft", admin, json).andExpect(status().isConflict());
        post("/api/aircraft", admin, json.replace("VT-AMZ", "bad reg").replace("\"MAA\"", "\"Chennai\""))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fields.registration").exists())
                .andExpect(jsonPath("$.fields.homeBase").exists());

        Long amg = aircraftId("VT-AMG");   // has an upcoming confirmed charter
        patch("/api/aircraft/" + amg + "/status", admin, "{\"status\":\"RETIRED\"}").andExpect(status().isConflict());
        patch("/api/aircraft/" + amg + "/status", engineer(), "{\"status\":\"RETIRED\"}").andExpect(status().isForbidden());

        Long amz = aircraftId("VT-AMZ");
        patch("/api/aircraft/" + amz + "/status", engineer(), "{\"status\":\"GROUNDED\"}").andExpect(status().isOk());
        post("/api/bookings", customer(), bookingJson(amz, slot(82, 10), 2, 2, null)).andExpect(status().isConflict());
        patch("/api/aircraft/" + amz + "/status", ops(), "{\"status\":\"ACTIVE\"}").andExpect(status().isOk());
        book(customer(), amz, slot(82, 10), 2, null);
    }
}
