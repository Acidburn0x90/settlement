package com.settlement.sim.core;

/**
 * Immutable integer voxel coordinate used by the pure simulation core so that domain
 * algorithms never need Minecraft's {@code BlockPos}.
 *
 * @param x world X coordinate
 * @param y world Y coordinate
 * @param z world Z coordinate
 */
public record IntPos(int x, int y, int z) implements Comparable<IntPos> {

    /**
     * Returns a new position offset by the supplied deltas.
     *
     * @param dx X delta
     * @param dy Y delta
     * @param dz Z delta
     * @return offset position
     * @throws ArithmeticException if any coordinate overflows {@code int}
     */
    public IntPos offset(int dx, int dy, int dz) {
        return new IntPos(Math.addExact(this.x, dx), Math.addExact(this.y, dy), Math.addExact(this.z, dz));
    }

    /**
     * Computes squared Euclidean distance between two positions.
     *
     * @param other other position
     * @return squared distance in blocks
     */
    public long distanceSquared(IntPos other) {
        long dx = (long) this.x - other.x;
        long dy = (long) this.y - other.y;
        long dz = (long) this.z - other.z;
        return dx * dx + dy * dy + dz * dz;
    }

    /**
     * Computes Euclidean distance between two positions.
     *
     * @param other other position
     * @return distance in blocks
     */
    public double distance(IntPos other) {
        return Math.sqrt((double) this.distanceSquared(other));
    }

    /** Orders positions bottom-up, then north-to-south, then west-to-east. */
    @Override
    public int compareTo(IntPos other) {
        int byY = Integer.compare(this.y, other.y);
        if (byY != 0) {
            return byY;
        }
        int byX = Integer.compare(this.x, other.x);
        if (byX != 0) {
            return byX;
        }
        return Integer.compare(this.z, other.z);
    }
}
