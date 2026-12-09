package com.settlement.sim.core.world;

/**
 * Scarce goods traded between settlements.
 */
public enum TradeResource {
    /** Staple calories. */
    GRAIN(1.0),
    /** Ring-fenced planting stock. */
    SEED(2.0),
    /** Building stone. */
    STONE(3.0),
    /** Structural timber. */
    TIMBER(2.0),
    /** Crafted tools and implements. */
    TOOLS(5.0);

    private final double basePrice;

    TradeResource(double basePrice) {
        this.basePrice = basePrice;
    }

    /** @return baseline emerald price per unit */
    public double basePrice() {
        return this.basePrice;
    }
}
