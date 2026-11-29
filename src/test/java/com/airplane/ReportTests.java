package com.airplane;

import org.junit.jupiter.api.Test;
import static org.hamcrest.Matchers.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class ReportTests extends ApiTestBase {

    @Test
    void dashboardReflectsSeedData() throws Exception {
        get("/api/reports/dashboard", ops()).andExpect(status().isOk())
                .andExpect(jsonPath("$.totalAircraft", greaterThanOrEqualTo(8)))
                .andExpect(jsonPath("$.grounded", greaterThanOrEqualTo(1)))
                .andExpect(jsonPath("$.inMaintenanceNow", greaterThanOrEqualTo(1)))   // VT-AMB check in progress
                .andExpect(jsonPath("$.inFlight", greaterThanOrEqualTo(1)))
                .andExpect(jsonPath("$.utilizationLast30Days", greaterThan(0.0)));
    }

    @Test
    void utilizationTransactionsAndSummary() throws Exception {
        String admin = admin();
        String range = "?from=" + TODAY.minusDays(29) + "&to=" + TODAY;
        get("/api/reports/utilization" + range, admin)
                .andExpect(jsonPath("$[?(@.registration == 'VT-AMF')].flights", hasItem(greaterThanOrEqualTo(1))))
                .andExpect(jsonPath("$[?(@.registration == 'VT-AMF')].bookedHours", hasItem(greaterThanOrEqualTo(3))))
                .andExpect(jsonPath("$[0].availableHours").value(360));
        get("/api/reports/transactions" + range, admin)
                .andExpect(jsonPath("$[*].bookingRef", hasItems("AMS-DEMO05", "AMS-DEMO06")));
        get("/api/reports/revenue" + range, admin).andExpect(jsonPath("$", hasSize(30)));
        get("/api/reports/bookings", ops()).andExpect(jsonPath("$[*].status", hasItems("CONFIRMED", "COMPLETED", "IN_FLIGHT")));
        get("/api/reports/maintenance", ops()).andExpect(jsonPath("$[*].title", hasItem("Hydraulic pump replacement")));
        get("/api/reports/utilization?from=" + TODAY + "&to=" + TODAY.minusDays(1), admin).andExpect(status().isBadRequest());
    }

    @Test
    void csvExportsDownload() throws Exception {
        String admin = admin();
        for (String type : new String[]{"bookings", "utilization", "transactions", "maintenance"}) {
            get("/api/reports/" + type + ".csv", admin).andExpect(status().isOk())
                    .andExpect(header().string("Content-Disposition", containsString(type + "-report.csv")));
        }
        get("/api/reports/bookings.csv", admin).andExpect(content().string(startsWith("booking_ref,customer")));
        get("/api/reports/unknown.csv", admin).andExpect(status().isNotFound());
        get("/api/reports/bookings.csv", ops()).andExpect(status().isForbidden());
    }
}
