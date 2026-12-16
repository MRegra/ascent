package dev.sobatista.ascent.meter;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RunningTotalsTest {
    /** A 1-row box whose area is exactly {@code area}. */
    private static RequestSpec spec(String strategy, int area) {
        return new RequestSpec(1, 1000, 1000, strategy, 0, 0, 0, 0, area - 1, 0);
    }

    private static Measured weighed(long weight) {
        return new Measured(new Counts(0, 0, 0), weight, 1, 0, 0);
    }

    /** Expected values were produced by the previous history-scanning implementation for this exact sequence. */
    @Test
    void estimatesMatchThePreviousImplementation() {
        MetricsStore store = new InMemoryMetricsStore();
        CostEstimator est = new CostEstimator(store, 7);
        long[][] bfs = {{100, 333}, {400, 1234}, {250, 777}, {37, 5}, {1024, 99999}, {3, 1}, {7, 13}};
        for (long[] s : bfs) {
            store.record(spec("BFS", (int) s[0]), weighed(s[1]));
        }
        store.record(spec("DFS", 50), weighed(10));
        assertEquals(1564, est.estimate(spec("BFS", 100)));
        assertEquals(15628, est.estimate(spec("BFS", 999)));
        assertEquals(16, est.estimate(spec("DFS", 80)));
        assertEquals(7 * 60, est.estimate(spec("A*", 60))); // unseen strategy falls back to the default
    }

    @Test
    void storeStateDoesNotGrowWithRecords() {
        InMemoryMetricsStore store = new InMemoryMetricsStore();
        store.record(spec("BFS", 10), weighed(5));
        store.record(spec("DFS", 10), weighed(5));
        int before = store.trackedStrategies();
        for (int i = 0; i < 200_000; i++) {
            store.record(spec(i % 2 == 0 ? "BFS" : "DFS", 10 + i % 50), weighed(i));
        }
        assertEquals(before, store.trackedStrategies(), "state is one running total per strategy, not a history");
        assertEquals(100_001, store.sampleCount("BFS"));
    }

    @Test
    void concurrentRecordsLoseNothing() throws Exception {
        InMemoryMetricsStore store = new InMemoryMetricsStore();
        ExecutorService pool = Executors.newFixedThreadPool(8);
        int perThread = 5_000;
        for (int t = 0; t < 8; t++) {
            pool.submit(() -> {
                for (int i = 0; i < perThread; i++) {
                    store.record(spec("BFS", 10), weighed(20)); // every ratio is exactly 2.0
                }
            });
        }
        pool.shutdown();
        assertTrue(pool.awaitTermination(30, TimeUnit.SECONDS));
        assertEquals(8L * perThread, store.sampleCount("BFS"));
        assertEquals(2.0, store.averageCostPerCell("BFS").orElseThrow(), 0.0);
    }
}
