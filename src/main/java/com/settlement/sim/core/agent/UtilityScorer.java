package com.settlement.sim.core.agent;

import com.settlement.sim.core.world.Season;

import java.util.Optional;
import java.util.OptionalDouble;

/**
 * Utility-based action scorer for settlement villagers.
 * <p>
 * Implements a satisficing priority ladder grounded in Chayanovian household economics:
 * survival eating dominates urgent hunger, crop tending dominates when ripe food is available
 * in the growing seasons, and harvest storage dominates when the villager carries a load and
 * the granary still has capacity.
 * <p>
 * Pure-Java domain model with zero Minecraft dependencies.
 */
public final class UtilityScorer {

    /** Utility assigned to eating while hunger is at or below {@link UtilityContext#EMERGENCY_HUNGER}. */
    public static final double EMERGENCY_EAT_UTILITY = 3.0;

    /** Maximum crop-tending utility at full ripeness. */
    public static final double MAX_TEND_UTILITY = 1.2;

    /** Maximum harvest-storage utility at a full carry. */
    public static final double MAX_STORE_UTILITY = 1.0;

    /** Crop count that saturates the tending utility curve. */
    public static final int TEND_SATURATION_CROPS = 8;

    /** Harvest count that saturates the storage utility curve. */
    public static final int STORE_SATURATION_HARVEST = 16;

    /** Cached action array to avoid {@link UtilityAction#values()} clones per evaluation. */
    private static final UtilityAction[] ACTIONS = UtilityAction.values();

    private UtilityScorer() {
    }

    /**
     * Scores one action for the supplied context. Scores are finite and non-negative.
     *
     * @param context villager signal snapshot
     * @param action  action to score
     * @return utility score ({@code >= 0.0})
     * @throws IllegalArgumentException if {@code context} or {@code action} is {@code null}
     */
    public static double score(UtilityContext context, UtilityAction action) {
        if (context == null || action == null) {
            throw new IllegalArgumentException("context and action must not be null");
        }
        return switch (action) {
            case EAT -> scoreEat(context);
            case TEND_CROP -> scoreTend(context);
            case STORE_HARVEST -> scoreStore(context);
        };
    }

    private static double scoreEat(UtilityContext context) {
        if (context.carriedFood() <= 0) {
            return 0.0;
        }
        if (context.hunger() <= UtilityContext.EMERGENCY_HUNGER) {
            return EMERGENCY_EAT_UTILITY;
        }
        if (context.hunger() >= UtilityContext.MAX_HUNGER) {
            return 0.0;
        }
        // Linear restoration value: fuller villagers gain less from eating
        return (double) (UtilityContext.MAX_HUNGER - context.hunger()) / UtilityContext.MAX_HUNGER
                * EMERGENCY_EAT_UTILITY;
    }

    private static double scoreTend(UtilityContext context) {
        if (context.ripeCrops() <= 0) {
            return 0.0;
        }
        double saturation = Math.min(1.0, (double) context.ripeCrops() / TEND_SATURATION_CROPS);
        return saturation * MAX_TEND_UTILITY * seasonalCropFactor(context.season());
    }

    private static double scoreStore(UtilityContext context) {
        if (context.carriedHarvest() <= 0 || context.granaryFree() <= 0) {
            return 0.0;
        }
        double saturation = Math.min(1.0, (double) context.carriedHarvest() / STORE_SATURATION_HARVEST);
        // A nearly full granary lowers the urgency of another deposit; an empty one maximises it.
        double stored = (double) context.granaryCalories();
        double capacityPressure = 1.0 - Math.clamp(stored / (stored + context.granaryFree()), 0.0, 1.0);
        return saturation * MAX_STORE_UTILITY * Math.max(0.5, capacityPressure);
    }

    private static double seasonalCropFactor(Season season) {
        return switch (season) {
            case SPRING -> 1.0;
            case SUMMER -> 1.2;
            case AUTUMN -> 1.1;
            case WINTER -> 0.0;
        };
    }

    /**
     * Chooses the highest-utility action. Ties resolve by enum declaration order so the
     * decision is deterministic (eating, then tending, then storing).
     *
     * @param context villager signal snapshot
     * @return highest-scoring action, or empty when every action scores zero
     */
    public static Optional<UtilityAction> choose(UtilityContext context) {
        if (context == null) {
            throw new IllegalArgumentException("context must not be null");
        }
        UtilityAction best = null;
        double bestScore = 0.0;
        for (UtilityAction action : ACTIONS) {
            double candidate = score(context, action);
            if (candidate > bestScore) {
                bestScore = candidate;
                best = action;
            }
        }
        return Optional.ofNullable(best);
    }

    /**
     * Scores every action for diagnostics and UI telemetry.
     *
     * @param context villager signal snapshot
     * @return per-action score map
     */
    public static java.util.Map<UtilityAction, Double> scoreAll(UtilityContext context) {
        if (context == null) {
            throw new IllegalArgumentException("context must not be null");
        }
        java.util.EnumMap<UtilityAction, Double> scores = new java.util.EnumMap<>(UtilityAction.class);
        for (UtilityAction action : ACTIONS) {
            scores.put(action, score(context, action));
        }
        return java.util.Collections.unmodifiableMap(scores);
    }

    /**
     * Returns the winning score for diagnostics.
     *
     * @param context villager signal snapshot
     * @return best score, or {@link OptionalDouble#empty()} if nothing is worth doing
     */
    public static OptionalDouble bestScore(UtilityContext context) {
        Optional<UtilityAction> action = choose(context);
        return action.isPresent()
                ? OptionalDouble.of(score(context, action.orElseThrow()))
                : OptionalDouble.empty();
    }
}
