package com.settlement.sim.core.town;

/**
 * Functional zones inside a Conzenian burgage plot.
 * <p>
 * A dwelling zone is the built frontage; an extension yard is the arable rear strip that
 * contributes to household output.
 * <p>
 * Pure-Java domain model with zero Minecraft dependencies.
 */
public enum PlotZone {
    /** Built dwelling frontage with only a small kitchen garden ({@code 15%} arable). */
    DWELLING(0.15),

    /** Rear extension yard given over to crops and livestock ({@code 100%} arable). */
    EXTENSION_YARD(1.00);

    private final double arableFraction;

    PlotZone(double arableFraction) {
        this.arableFraction = arableFraction;
    }

    /** @return fraction of the plot area usable for cultivation in {@code [0.0, 1.0]} */
    public double arableFraction() {
        return this.arableFraction;
    }
}
