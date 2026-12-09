package com.settlement.sim.core.agent;

import com.settlement.sim.core.world.Season;

/**
 * Immutable snapshot of the signals used to score one villager's next economic action.
 *
 * @param hunger          current hunger level, {@code 0} (starving) to {@code 20} (full)
 * @param carriedFood     food items the villager can eat immediately ({@code >= 0})
 * @param ripeCrops       ripe crops within the villager's working radius ({@code >= 0})
 * @param granaryCalories communal granary calorie units ({@code >= 0})
 * @param granaryFree     free communal granary capacity ({@code >= 0})
 * @param carriedHarvest  harvest units currently carried ({@code >= 0})
 * @param season          active season
 */
public record UtilityContext(
        int hunger,
        int carriedFood,
        int ripeCrops,
        long granaryCalories,
        long granaryFree,
        long carriedHarvest,
        Season season
) {

    /** Maximum vanilla hunger value. */
    public static final int MAX_HUNGER = 20;

    /** Hunger at or below which eating overrides all other work. */
    public static final int EMERGENCY_HUNGER = 6;

    /** Validates all counts and the season. */
    public UtilityContext {
        if (hunger < 0 || hunger > MAX_HUNGER) {
            throw new IllegalArgumentException("hunger must be within [0, " + MAX_HUNGER + "]");
        }
        if (carriedFood < 0 || ripeCrops < 0 || granaryCalories < 0 || granaryFree < 0 || carriedHarvest < 0) {
            throw new IllegalArgumentException("counts must be >= 0");
        }
        if (season == null) {
            throw new IllegalArgumentException("season must not be null");
        }
    }
}
