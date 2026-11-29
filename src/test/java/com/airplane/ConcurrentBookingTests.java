package com.airplane;

import org.junit.jupiter.api.Test;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.*;
import static org.assertj.core.api.Assertions.assertThat;

/** Risk P1-01: several customers booking the same aircraft for the same slot at the same moment. */
class ConcurrentBookingTests extends ApiTestBase {

    @Test
    void onlyOneOfManySimultaneousBookingsSucceeds() throws Exception {
        String token = customer();
        String json = bookingJson(aircraftId("VT-AMG"), slot(90, 10), 6, 4, null);
        int n = 8;
        ExecutorService pool = Executors.newFixedThreadPool(n);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<Integer>> results = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            results.add(pool.submit(() -> {
                start.await();
                return post("/api/bookings", token, json).andReturn().getResponse().getStatus();
            }));
        }
        start.countDown();
        List<Integer> codes = new ArrayList<>();
        for (Future<Integer> f : results) codes.add(f.get(30, TimeUnit.SECONDS));
        pool.shutdown();
        assertThat(codes).filteredOn(c -> c == 201).hasSize(1);
        assertThat(codes).filteredOn(c -> c == 409).hasSize(n - 1);
    }
}
