package com.settlement.sim.core.world;

import java.util.UUID;

/**
 * One resource transfer between settlements.
 *
 * @param from         exporting settlement
 * @param to           importing settlement
 * @param resource     traded resource
 * @param amount       units transferred ({@code > 0})
 * @param flowStrength XTENT-attenuated gravity strength
 */
public record TradeFlow(UUID from, UUID to, TradeResource resource, long amount, double flowStrength) {

    /** Validates fields. */
    public TradeFlow {
        if (from == null || to == null || resource == null) {
            throw new IllegalArgumentException("from, to, and resource must not be null");
        }
        if (from.equals(to)) {
            throw new IllegalArgumentException("trade endpoints must differ");
        }
        if (amount <= 0) {
            throw new IllegalArgumentException("amount must be > 0");
        }
        if (!Double.isFinite(flowStrength) || flowStrength < 0.0) {
            throw new IllegalArgumentException("flowStrength must be finite and >= 0.0");
        }
    }
}
