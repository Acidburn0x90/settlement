package com.settlement.sim.core.town;

import java.util.UUID;

/**
 * A Conzenian burgage plot: a dwelling and rear extension yard with a life cycle and
 * soil-dependent agricultural output.
 * <p>
 * Pure-Java domain model with zero Minecraft dependencies.
 */
public final class Plot {

    /** Arable area (in blocks) at which the geometry factor saturates to {@code 1.0}. */
    public static final int FULL_OUTPUT_AREA = 64;

    /** Minimum permitted plot area in blocks. */
    public static final int MIN_AREA = 1;

    private final UUID id;
    private final int originX;
    private final int originZ;
    private final int area;
    private final PlotZone zone;
    private final double slope;

    private double soilFertility;
    private BurgageCycle cycle = BurgageCycle.INSTITUTIVE;
    private int shiftsInCycle;
    private int fallowShifts;

    /**
     * Creates a new plot in the {@link BurgageCycle#INSTITUTIVE} stage.
     *
     * @param id            unique non-null plot identifier
     * @param originX       minimum world X coordinate of the plot
     * @param originZ       minimum world Z coordinate of the plot
     * @param area          plot area in blocks ({@code >= 1})
     * @param zone          functional zone
     * @param soilFertility initial soil fertility within {@code [0.0, 1.0]}
     * @param slope         terrain slope gradient ({@code >= 0.0})
     * @throws IllegalArgumentException if any argument is invalid
     */
    public Plot(UUID id, int originX, int originZ, int area, PlotZone zone, double soilFertility, double slope) {
        if (id == null) {
            throw new IllegalArgumentException("id must not be null");
        }
        if (area < MIN_AREA) {
            throw new IllegalArgumentException("area must be >= " + MIN_AREA);
        }
        if (zone == null) {
            throw new IllegalArgumentException("zone must not be null");
        }
        if (!Double.isFinite(soilFertility) || soilFertility < 0.0 || soilFertility > 1.0) {
            throw new IllegalArgumentException("soilFertility must be finite within [0.0, 1.0]");
        }
        if (!Double.isFinite(slope) || slope < 0.0) {
            throw new IllegalArgumentException("slope must be finite and >= 0.0");
        }
        this.id = id;
        this.originX = originX;
        this.originZ = originZ;
        this.area = area;
        this.zone = zone;
        this.soilFertility = soilFertility;
        this.slope = slope;
    }

    /**
     * Advances the plot by one economic shift.
     *
     * @param occupancyRatio fraction of plot capacity in use ({@code 0.0..1.0})
     * @return the resulting cycle stage
     * @throws IllegalArgumentException if {@code occupancyRatio} is outside {@code [0.0, 1.0]}
     */
    public BurgageCycle advanceShift(double occupancyRatio) {
        if (!Double.isFinite(occupancyRatio) || occupancyRatio < 0.0 || occupancyRatio > 1.0) {
            throw new IllegalArgumentException("occupancyRatio must be finite within [0.0, 1.0]");
        }
        this.shiftsInCycle = Math.addExact(this.shiftsInCycle, 1);
        if (this.cycle == BurgageCycle.FALLOW) {
            this.fallowShifts = Math.addExact(this.fallowShifts, 1);
        }
        BurgageCycle next = this.cycle.advance(occupancyRatio, this.shiftsInCycle);
        if (next != this.cycle) {
            this.cycle = next;
            this.shiftsInCycle = 0;
            if (next != BurgageCycle.FALLOW) {
                this.fallowShifts = 0;
            }
        }
        return this.cycle;
    }

    /**
     * Applies harvest nutrient exhaustion, reducing soil fertility.
     *
     * @param amount non-negative fertility delta
     * @throws IllegalArgumentException if {@code amount} is negative or non-finite
     */
    public void applyHarvestExhaustion(double amount) {
        if (!Double.isFinite(amount) || amount < 0.0) {
            throw new IllegalArgumentException("amount must be finite and >= 0.0");
        }
        this.soilFertility = Math.clamp(this.soilFertility - amount, 0.0, 1.0);
    }

    /**
     * Restores soil fertility through fallow resting or crop rotation.
     *
     * @param amount non-negative fertility recovery
     * @throws IllegalArgumentException if {@code amount} is negative or non-finite
     */
    public void applyFallowRecovery(double amount) {
        if (!Double.isFinite(amount) || amount < 0.0) {
            throw new IllegalArgumentException("amount must be finite and >= 0.0");
        }
        this.soilFertility = Math.clamp(this.soilFertility + amount, 0.0, 1.0);
    }

    /**
     * Returns the fraction of the plot that is cultivable.
     *
     * @return arable area in blocks
     */
    public double arableArea() {
        return this.area * this.zone.arableFraction();
    }

    /**
     * Returns the geometry saturation factor for the arable area.
     *
     * @return factor within {@code [0.0, 1.0]}
     */
    public double geometryFactor() {
        return Math.clamp(this.arableArea() / FULL_OUTPUT_AREA, 0.0, 1.0);
    }

    /**
     * Returns the combined output multiplier from soil, slope, cycle, fallow recovery, zone, and area.
     *
     * @return output multiplier
     */
    public double outputMultiplier() {
        return SoilYield.multiplier(this.soilFertility, this.slope, this.cycle, this.fallowShifts)
                * this.geometryFactor();
    }

    /**
     * Applies the plot's output multiplier to a base harvest.
     *
     * @param baseHarvest base harvest units ({@code >= 0})
     * @return adjusted harvest units
     */
    public long applyToHarvest(long baseHarvest) {
        return SoilYield.apply(baseHarvest, this.outputMultiplier());
    }

    /** @return unique plot identifier */
    public UUID getId() {
        return this.id;
    }

    /** @return minimum world X coordinate */
    public int getOriginX() {
        return this.originX;
    }

    /** @return minimum world Z coordinate */
    public int getOriginZ() {
        return this.originZ;
    }

    /** @return plot area in blocks */
    public int getArea() {
        return this.area;
    }

    /** @return functional zone */
    public PlotZone getZone() {
        return this.zone;
    }

    /** @return current soil fertility within {@code [0.0, 1.0]} */
    public double getSoilFertility() {
        return this.soilFertility;
    }

    /** @return terrain slope gradient ({@code >= 0.0}) */
    public double getSlope() {
        return this.slope;
    }

    /** @return current burgage cycle stage */
    public BurgageCycle getCycle() {
        return this.cycle;
    }

    /** @return consecutive shifts spent in the current stage */
    public int getShiftsInCycle() {
        return this.shiftsInCycle;
    }

    /** @return consecutive fallow shifts accumulated during {@link BurgageCycle#FALLOW} */
    public int getFallowShifts() {
        return this.fallowShifts;
    }
}
