package com.settlement.sim.core.town;

/**
 * Dynamic agrarian yield curves combining soil fertility, terrain slope, burgage-cycle stage,
 * and fallow recovery time.
 * <p>
 * Pure-Java domain model with zero Minecraft dependencies.
 */
public final class SoilYield {

    /** Slope penalty coefficient: steeper fields lose output faster. */
    public static final double SLOPE_PENALTY = 0.35;

    /** Maximum multiplier returned by the curve (fertile, flat, climax plot, fully recovered). */
    public static final double MAX_MULTIPLIER = 1.25;

    /** Minimum multiplier returned by the curve (exhausted fallow plot on a cliff). */
    public static final double MIN_MULTIPLIER = 0.0;

    /** Baseline productivity retained by a freshly abandoned fallow plot. */
    private static final double FALLOW_RECOVERY_BASE = 0.25;

    private SoilYield() {
    }

    /**
     * Computes the agricultural output multiplier for a plot.
     *
     * @param fertility     soil nutrient level within {@code [0.0, 1.0]}
     * @param slope         local slope gradient ({@code >= 0.0})
     * @param cycle         current burgage cycle stage
     * @param fallowShifts  shifts spent fallow ({@code >= 0}); only used during {@code FALLOW}
     * @return finite output multiplier within {@code [MIN_MULTIPLIER, MAX_MULTIPLIER]}
     * @throws IllegalArgumentException if any argument is invalid or {@code cycle} is {@code null}
     */
    public static double multiplier(double fertility, double slope, BurgageCycle cycle, int fallowShifts) {
        if (!Double.isFinite(fertility) || fertility < 0.0 || fertility > 1.0) {
            throw new IllegalArgumentException("fertility must be finite within [0.0, 1.0]");
        }
        if (!Double.isFinite(slope) || slope < 0.0) {
            throw new IllegalArgumentException("slope must be finite and >= 0.0");
        }
        if (cycle == null) {
            throw new IllegalArgumentException("cycle must not be null");
        }
        if (fallowShifts < 0) {
            throw new IllegalArgumentException("fallowShifts must be >= 0");
        }

        double slopeFactor = 1.0 / (1.0 + SLOPE_PENALTY * slope);
        double cycleFactor = cycle.baseOutputFactor();
        if (cycle == BurgageCycle.FALLOW) {
            double recovery = Math.min(1.0, (double) fallowShifts / BurgageCycle.FALLOW_RECOVERY_SHIFTS);
            cycleFactor = FALLOW_RECOVERY_BASE + (1.0 - FALLOW_RECOVERY_BASE) * recovery * 0.5;
        }
        return Math.clamp(fertility * slopeFactor * cycleFactor, MIN_MULTIPLIER, MAX_MULTIPLIER);
    }

    /**
     * Applies the output multiplier to a base harvest.
     *
     * @param baseHarvest base units ({@code >= 0})
     * @param multiplier  output multiplier ({@code >= 0})
     * @return rounded harvest units ({@code >= 0})
     * @throws IllegalArgumentException if either argument is negative or non-finite
     */
    public static long apply(long baseHarvest, double multiplier) {
        if (baseHarvest < 0) {
            throw new IllegalArgumentException("baseHarvest must be >= 0");
        }
        if (!Double.isFinite(multiplier) || multiplier < 0.0) {
            throw new IllegalArgumentException("multiplier must be finite and >= 0.0");
        }
        return Math.round(baseHarvest * multiplier);
    }
}
