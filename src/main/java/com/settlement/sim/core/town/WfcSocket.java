package com.settlement.sim.core.town;

/**
 * Horizontal edge compatibility sockets used by {@link WfcTownSolver} to stitch
 * 4-neighbor {@code 5x5} settlement modules without cliff or wall mismatches.
 */
public enum WfcSocket {
    /** Open terrain or farmland. */
    OPEN,
    /** Road or avenue corridor. */
    PATH,
    /** Central plaza, well, market, or cathedral nave. */
    PLAZA,
    /** Habitable structure or workshop. */
    BUILDING,
    /** Outer palisade or citadel wall. */
    PERIMETER,
    /** River, lake, or waterfront quay. */
    WATER;

    /**
     * Returns whether this socket can connect orthogonally to {@code other}.
     * The relation is symmetric across all socket pairs.
     *
     * @param other neighbor socket (must not be {@code null})
     * @return {@code true} if the two modules may be placed side by side
     * @throws IllegalArgumentException if {@code other} is {@code null}
     */
    public boolean compatibleWith(WfcSocket other) {
        if (other == null) {
            throw new IllegalArgumentException("other must not be null");
        }
        return switch (this) {
            case OPEN -> other != PLAZA;
            case PATH -> true;
            case PLAZA -> other == PATH || other == PLAZA || other == BUILDING || other == WATER;
            case BUILDING -> true;
            case PERIMETER -> other != PLAZA;
            case WATER -> true;
        };
    }
}
