package com.settlement.sim.core.town;

import com.settlement.sim.core.IntPos;

import java.util.Comparator;

/**
 * One ordered construction step.
 *
 * @param pos    target voxel
 * @param action action to perform
 */
public record BuildStep(IntPos pos, BuildAction action) {

    /** Validates non-null fields. */
    public BuildStep {
        if (pos == null || action == null) {
            throw new IllegalArgumentException("pos and action must not be null");
        }
    }

    /**
     * Canonical execution order: liquid clears (top-down), foliage clears (top-down),
     * then placements bottom-up.
     */
    public static final Comparator<BuildStep> EXECUTION_ORDER = (a, b) -> {
        int byPhase = Integer.compare(a.action().phase(), b.action().phase());
        if (byPhase != 0) {
            return byPhase;
        }
        int byY = a.action() == BuildAction.PLACE
                ? Integer.compare(a.pos().y(), b.pos().y())
                : Integer.compare(b.pos().y(), a.pos().y());
        if (byY != 0) {
            return byY;
        }
        int byX = Integer.compare(a.pos().x(), b.pos().x());
        return byX != 0 ? byX : Integer.compare(a.pos().z(), b.pos().z());
    };
}
