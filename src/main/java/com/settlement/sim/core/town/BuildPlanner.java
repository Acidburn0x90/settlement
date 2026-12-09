package com.settlement.sim.core.town;

import com.settlement.sim.core.IntPos;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Pure-Java planner that orders construction work so builders never place a block into
 * liquid, foliage, or unsupported air.
 * <p>
 * Execution order: liquid clears top-down, foliage clears top-down, then solid placements
 * bottom-up layer by layer.
 * <p>
 * Pure-Java domain model with zero Minecraft dependencies.
 */
public final class BuildPlanner {

    private BuildPlanner() {
    }

    /**
     * Immutable ordered construction program.
     *
     * @param steps ordered steps
     */
    public record BuildPlan(List<BuildStep> steps) {
        /** Validates and defensively copies the step list. */
        public BuildPlan {
            if (steps == null) {
                throw new IllegalArgumentException("steps must be non-null and contain no nulls");
            }
            for (int i = 0, n = steps.size(); i < n; i++) {
                if (steps.get(i) == null) {
                    throw new IllegalArgumentException("steps must be non-null and contain no nulls");
                }
            }
            steps = List.copyOf(steps);
        }

        /** @return {@code true} when there is nothing left to build */
        public boolean isEmpty() {
            return this.steps.isEmpty();
        }

        /** @return number of steps */
        public int size() {
            return this.steps.size();
        }
    }

    /**
     * Orders an arbitrary set of construction steps into a safe execution program.
     *
     * @param steps unordered steps (duplicates of the same position and action are collapsed)
     * @return ordered {@link BuildPlan}
     * @throws IllegalArgumentException if {@code steps} or any element is {@code null}
     */
    public static BuildPlan order(Collection<BuildStep> steps) {
        if (steps == null) {
            throw new IllegalArgumentException("steps must not be null");
        }
        Set<BuildStep> unique = new HashSet<>();
        for (BuildStep step : steps) {
            if (step == null) {
                throw new IllegalArgumentException("steps must not contain nulls");
            }
            unique.add(step);
        }
        List<BuildStep> ordered = new ArrayList<>(unique);
        ordered.sort(BuildStep.EXECUTION_ORDER);
        return new BuildPlan(ordered);
    }

    /**
     * Builds a plan for a solid column footprint, adding clear steps for obstructing voxels.
     *
     * @param placements solid blocks to place
     * @param liquids    liquid voxels to clear
     * @param foliage    foliage voxels to clear
     * @return ordered {@link BuildPlan}
     */
    public static BuildPlan plan(
            Collection<IntPos> placements,
            Collection<IntPos> liquids,
            Collection<IntPos> foliage
    ) {
        if (placements == null || liquids == null || foliage == null) {
            throw new IllegalArgumentException("collections must not be null");
        }
        List<BuildStep> steps = new ArrayList<>(placements.size() + liquids.size() + foliage.size());
        addAll(steps, liquids, BuildAction.CLEAR_LIQUID);
        addAll(steps, foliage, BuildAction.CLEAR_FOLIAGE);
        addAll(steps, placements, BuildAction.PLACE);
        return order(steps);
    }

    private static void addAll(List<BuildStep> steps, Collection<IntPos> positions, BuildAction action) {
        for (IntPos position : positions) {
            if (position == null) {
                throw new IllegalArgumentException("positions must not contain nulls");
            }
            steps.add(new BuildStep(position, action));
        }
    }

    /**
     * Returns a defensive unmodifiable view of an ordered plan.
     *
     * @param plan plan to inspect
     * @return immutable step list
     */
    public static List<BuildStep> steps(BuildPlan plan) {
        if (plan == null) {
            throw new IllegalArgumentException("plan must not be null");
        }
        return Collections.unmodifiableList(plan.steps());
    }
}
