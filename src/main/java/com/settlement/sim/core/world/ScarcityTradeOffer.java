package com.settlement.sim.core.world;

import java.util.UUID;

/**
 * Scarcity-priced villager trade offer derived from a settlement's regional balance.
 *
 * @param settlement  offering settlement
 * @param resource    traded resource
 * @param amount      units offered ({@code > 0})
 * @param emeralds    total emerald cost for {@code amount} units after scarcity and stage adjustment
 * @param scarcity    scarcity premium multiplier ({@code >= 0.0})
 */
public record ScarcityTradeOffer(UUID settlement, TradeResource resource, long amount, double emeralds, double scarcity) {

    /** Validates fields. */
    public ScarcityTradeOffer {
        if (settlement == null || resource == null) {
            throw new IllegalArgumentException("settlement and resource must not be null");
        }
        if (amount <= 0) {
            throw new IllegalArgumentException("amount must be > 0");
        }
        if (!Double.isFinite(emeralds) || emeralds < 0.0) {
            throw new IllegalArgumentException("emeralds must be finite and >= 0.0");
        }
        if (!Double.isFinite(scarcity) || scarcity < 0.0) {
            throw new IllegalArgumentException("scarcity must be finite and >= 0.0");
        }
    }
}
