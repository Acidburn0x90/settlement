package com.settlement.sim.core.world;

import java.util.Collections;
import java.util.EnumMap;
import java.util.Map;
import java.util.UUID;

/**
 * Settlement node in the regional trade network.
 *
 * @param id         unique settlement identifier
 * @param x          world X of the settlement centre
 * @param z          world Z of the settlement centre
 * @param population citizen count ({@code >= 0})
 * @param surplus    per-resource balance; positive means surplus, negative means deficit
 */
public record SettlementNode(UUID id, double x, double z, int population, Map<TradeResource, Long> surplus) {

    /** Validates and immutably copies the surplus map. */
    public SettlementNode {
        if (id == null) {
            throw new IllegalArgumentException("id must not be null");
        }
        if (!Double.isFinite(x) || !Double.isFinite(z)) {
            throw new IllegalArgumentException("x and z must be finite");
        }
        if (population < 0) {
            throw new IllegalArgumentException("population must be >= 0");
        }
        if (surplus == null) {
            throw new IllegalArgumentException("surplus must not be null");
        }
        EnumMap<TradeResource, Long> copy = new EnumMap<>(TradeResource.class);
        for (Map.Entry<TradeResource, Long> entry : surplus.entrySet()) {
            if (entry.getKey() == null || entry.getValue() == null) {
                throw new IllegalArgumentException("surplus entries must not be null");
            }
            copy.put(entry.getKey(), entry.getValue());
        }
        surplus = Collections.unmodifiableMap(copy);
    }

    /**
     * Returns the balance for a resource.
     *
     * @param resource resource to inspect
     * @return surplus (positive) or deficit (negative); zero when absent
     */
    public long surplusOf(TradeResource resource) {
        if (resource == null) {
            throw new IllegalArgumentException("resource must not be null");
        }
        return this.surplus.getOrDefault(resource, 0L);
    }

    /**
     * Returns Euclidean distance to another node.
     *
     * @param other other settlement node
     * @return distance in blocks
     */
    public double distanceTo(SettlementNode other) {
        if (other == null) {
            throw new IllegalArgumentException("other must not be null");
        }
        double dx = this.x - other.x;
        double dz = this.z - other.z;
        return Math.hypot(dx, dz);
    }
}
