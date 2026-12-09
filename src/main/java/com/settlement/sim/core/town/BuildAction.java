package com.settlement.sim.core.town;

/**
 * Ordered construction action produced by {@link BuildPlanner}.
 */
public enum BuildAction {
    /** Remove liquid source blocks before any solid placement. */
    CLEAR_LIQUID(0),
    /** Remove foliage/logs that would obstruct the build volume. */
    CLEAR_FOLIAGE(1),
    /** Place the planned solid block. */
    PLACE(2);

    private final int phase;

    BuildAction(int phase) {
        this.phase = phase;
    }

    /** @return execution phase; clears run before placements */
    public int phase() {
        return this.phase;
    }
}
