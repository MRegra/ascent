package dev.sobatista.ascent.meter;

import java.util.HashMap;
import java.util.Map;
import java.util.OptionalDouble;

/**
 * A thread-safe in-memory metrics store holding one running total per strategy (sum of weight/area and a sample
 * count) instead of every request. The roadmap swaps in a shared/durable backend without touching callers.
 *
 * <p>Thread safety: every access to the totals happens under this object's monitor, so concurrent
 * {@code record} calls cannot lose updates and a reader sees a consistent (sum, count) pair. The critical
 * sections are a map lookup and two additions, so contention is negligible. Adding ratios sequentially under one
 * lock also keeps the floating-point result identical to the old history scan (same additions, same order).
 */
public final class InMemoryMetricsStore implements MetricsStore {
    private static final class Totals {
        double sumRatio;
        long count;
    }

    private final Map<String, Totals> totals = new HashMap<>();

    @Override
    public synchronized void record(RequestSpec spec, Measured measured) {
        long area = spec.boxArea();
        if (area <= 0) {
            return; // never contributed to an estimate, so there is nothing to keep
        }
        Totals t = totals.computeIfAbsent(spec.strategy(), k -> new Totals());
        t.sumRatio += (double) measured.weight() / area;
        t.count++;
    }

    @Override
    public synchronized OptionalDouble averageCostPerCell(String strategy) {
        Totals t = totals.get(strategy);
        return t == null || t.count == 0 ? OptionalDouble.empty() : OptionalDouble.of(t.sumRatio / t.count);
    }

    /** Number of recorded samples for a strategy (0 if none). */
    public synchronized long sampleCount(String strategy) {
        Totals t = totals.get(strategy);
        return t == null ? 0 : t.count;
    }

    /** How many strategies have a running total; bounded by the number of distinct strategies, not requests. */
    public synchronized int trackedStrategies() {
        return totals.size();
    }
}
