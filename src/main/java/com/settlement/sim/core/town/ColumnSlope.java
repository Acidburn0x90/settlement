package com.settlement.sim.core.town;

/**
 * Immutable terrain column measurement combining surface elevation and local slope gradient.
 *
 * @param surfaceY      world Y coordinate of the topmost surface block at the scanned column
 * @param slopeGradient dimensionless local terrain gradient magnitude ({@code ||grad(h)|| >= 0.0})
 */
public record ColumnSlope(int surfaceY, double slopeGradient) {

    /**
     * Validates that {@code slopeGradient} is finite and non-negative.
     *
     * @throws IllegalArgumentException if {@code slopeGradient} is non-finite or {@code < 0.0}
     */
    public ColumnSlope {
        if (!Double.isFinite(slopeGradient) || slopeGradient < 0.0) {
            throw new IllegalArgumentException("slopeGradient must be finite and >= 0.0");
        }
    }
}
