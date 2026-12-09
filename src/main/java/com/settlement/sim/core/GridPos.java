package com.settlement.sim.core;

/**
 * Immutable 2D column coordinate for grid-based town morphology algorithms.
 *
 * @param x grid X index
 * @param z grid Z index
 */
public record GridPos(int x, int z) implements Comparable<GridPos> {

    /**
     * Returns a new column offset by the supplied deltas.
     *
     * @param dx X delta
     * @param dz Z delta
     * @return offset column
     * @throws ArithmeticException if a coordinate overflows {@code int}
     */
    public GridPos offset(int dx, int dz) {
        return new GridPos(Math.addExact(this.x, dx), Math.addExact(this.z, dz));
    }

    /**
     * Computes squared Euclidean distance.
     *
     * @param other other column
     * @return squared distance
     */
    public long distanceSquared(GridPos other) {
        long dx = (long) this.x - other.x;
        long dz = (long) this.z - other.z;
        return dx * dx + dz * dz;
    }

    /**
     * Computes Euclidean distance.
     *
     * @param other other column
     * @return distance
     */
    public double distance(GridPos other) {
        return Math.sqrt((double) this.distanceSquared(other));
    }

    /** Orders west-to-east, then north-to-south. */
    @Override
    public int compareTo(GridPos other) {
        int byX = Integer.compare(this.x, other.x);
        return byX != 0 ? byX : Integer.compare(this.z, other.z);
    }
}
