package com.settlement.sim.core.town;

/**
 * Road surface tiers produced by {@link RoadUpgrader}.
 * <p>
 * {@code pathfindingMalus} and {@code walkSpeedBonus} are tuning values consumed by the
 * Minecraft pathfinding adapter; lower malus and higher speed bonus make a tier more attractive.
 */
public enum PathTier {
    /** Untracked natural ground. */
    NONE(0.00, 1.00, 0.00),
    /** Packed dirt desire line. */
    DIRT(0.25, 0.60, 0.10),
    /** Gravel road with improved drainage. */
    GRAVEL(0.50, 0.35, 0.15),
    /** Cobbled town street carrying the highest traffic. */
    COBBLE(0.75, 0.15, 0.20);

    private final double minPheromone;
    private final double pathfindingMalus;
    private final double walkSpeedBonus;

    PathTier(double minPheromone, double pathfindingMalus, double walkSpeedBonus) {
        this.minPheromone = minPheromone;
        this.pathfindingMalus = pathfindingMalus;
        this.walkSpeedBonus = walkSpeedBonus;
    }

    /** @return minimum pheromone concentration required for this tier */
    public double minPheromone() {
        return this.minPheromone;
    }

    /** @return pathfinding malus multiplier ({@code 0.0..1.0}) */
    public double pathfindingMalus() {
        return this.pathfindingMalus;
    }

    /** @return walk speed bonus fraction */
    public double walkSpeedBonus() {
        return this.walkSpeedBonus;
    }

    /**
     * Selects the highest tier whose threshold is met.
     *
     * @param pheromone pheromone concentration ({@code >= 0.0})
     * @return matching tier, never {@code null}
     * @throws IllegalArgumentException if {@code pheromone} is negative or non-finite
     */
    public static PathTier fromPheromone(double pheromone) {
        if (!Double.isFinite(pheromone) || pheromone < 0.0) {
            throw new IllegalArgumentException("pheromone must be finite and >= 0.0");
        }
        if (pheromone >= COBBLE.minPheromone) {
            return COBBLE;
        }
        if (pheromone >= GRAVEL.minPheromone) {
            return GRAVEL;
        }
        if (pheromone >= DIRT.minPheromone) {
            return DIRT;
        }
        return NONE;
    }
}
