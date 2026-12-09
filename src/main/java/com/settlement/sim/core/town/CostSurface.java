package com.settlement.sim.core.town;

import com.settlement.sim.core.GridPos;

/**
 * Cost surface supplied to {@link AcoPathwalker}.
 * <p>
 * Impassable tiles return {@link Double#POSITIVE_INFINITY}.
 */
@FunctionalInterface
public interface CostSurface {

    /**
     * Returns the traversal cost of a column.
     *
     * @param pos grid column
     * @return finite positive cost, or {@link Double#POSITIVE_INFINITY} when impassable
     */
    double cost(GridPos pos);

    /**
     * Returns whether a column can be entered.
     *
     * @param pos grid column
     * @return {@code true} when {@link #cost(GridPos)} is finite
     */
    default boolean passable(GridPos pos) {
        return Double.isFinite(this.cost(pos));
    }
}
