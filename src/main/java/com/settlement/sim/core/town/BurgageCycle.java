package com.settlement.sim.core.town;

/**
 * Conzenian burgage cycle describing the life cycle of an urban plot.
 * <p>
 * The sequence is {@code INSTITUTIVE -> REPLETIVE -> CLIMAX -> FALLOW}, after which a plot can be
 * re-instituted once a fallow recovery period has elapsed.
 * <p>
 * Pure-Java domain model with zero Minecraft dependencies.
 */
public enum BurgageCycle {
    /** Initial building phase with low developed density. */
    INSTITUTIVE(0.50),

    /** Infill phase where yards acquire secondary structures. */
    REPLETIVE(0.85),

    /** Peak density phase with maximum arable and structural output. */
    CLIMAX(1.00),

    /** Decay phase where structures are abandoned and soil recovers. */
    FALLOW(0.30);

    /** Number of shifts a plot must remain fallow before re-institution. */
    public static final int FALLOW_RECOVERY_SHIFTS = 40;

    /** Occupancy ratio at which {@code REPLETIVE} matures into {@code CLIMAX}. */
    public static final double CLIMAX_OCCUPANCY = 0.85;

    /** Occupancy ratio at or below which {@code CLIMAX} decays into {@code FALLOW}. */
    public static final double ABANDONMENT_OCCUPANCY = 0.35;

    private final double baseOutputFactor;

    BurgageCycle(double baseOutputFactor) {
        this.baseOutputFactor = baseOutputFactor;
    }

    /**
     * Returns the cycle's baseline agricultural output factor before soil and fallow adjustments.
     *
     * @return output factor in {@code (0.0, 1.0]}
     */
    public double baseOutputFactor() {
        return this.baseOutputFactor;
    }

    /**
     * Computes the next cycle stage from occupancy and time spent in the current stage.
     *
     * @param occupancyRatio  fraction of plot capacity in use ({@code 0.0..1.0})
     * @param shiftsInCycle   consecutive shifts spent in this stage ({@code >= 0})
     * @return next stage (may be {@code this} when no transition applies)
     * @throws IllegalArgumentException if arguments are outside their valid ranges
     */
    public BurgageCycle advance(double occupancyRatio, int shiftsInCycle) {
        if (!Double.isFinite(occupancyRatio) || occupancyRatio < 0.0 || occupancyRatio > 1.0) {
            throw new IllegalArgumentException("occupancyRatio must be finite within [0.0, 1.0]");
        }
        if (shiftsInCycle < 0) {
            throw new IllegalArgumentException("shiftsInCycle must be >= 0");
        }
        return switch (this) {
            case INSTITUTIVE -> shiftsInCycle > 0 && occupancyRatio > 0.0 ? REPLETIVE : this;
            case REPLETIVE -> occupancyRatio >= CLIMAX_OCCUPANCY ? CLIMAX : this;
            case CLIMAX -> occupancyRatio <= ABANDONMENT_OCCUPANCY ? FALLOW : this;
            case FALLOW -> shiftsInCycle >= FALLOW_RECOVERY_SHIFTS ? INSTITUTIVE : this;
        };
    }
}
