package dev.sobatista.ascent.meter;

import java.util.OptionalDouble;

/**
 * Where measured request costs are kept so the estimator can learn from them. In the cloud this is a shared,
 * durable store (the "MSS"); here the interface is tiny and the backing store is pluggable.
 *
 * <p>The store keeps running aggregates, not a per-request history, so memory and read cost stay constant no
 * matter how many requests have been served.
 */
public interface MetricsStore {
    void record(RequestSpec spec, Measured measured);

    /**
     * The mean of {@code weight / boxArea} over all recorded requests of {@code strategy} whose box area is
     * positive, or empty if there are none.
     */
    OptionalDouble averageCostPerCell(String strategy);
}
