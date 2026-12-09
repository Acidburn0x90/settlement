package com.settlement.sim.core.town;

import java.util.Optional;

/**
 * Output port for querying voxel terrain geometry and buildability.
 * <p>
 * Phase 1 terrain evaluation port used by settlement layout algorithms
 * to inspect slope, elevation deltas, and contiguous build footprints without
 * coupling the domain logic directly to Minecraft world structures.
 */
public interface TerrainScannerPort {

    /**
     * Scans the surface elevation and local vertical slope gradient at a world column.
     *
     * @param x the world X coordinate
     * @param z the world Z coordinate
     * @return {@link Optional} containing {@link ColumnSlope} ({@code surfaceY} and non-negative
     *         {@code slopeGradient}), or {@link Optional#empty()} if the column is unloaded,
     *         void, or out of world bounds
     */
    Optional<ColumnSlope> scanColumnSlope(int x, int z);

    /**
     * Checks whether a region of given dimensions is suitable for construction.
     *
     * @param originX lower X bound
     * @param originZ lower Z bound
     * @param width   footprint width along X
     * @param depth   footprint depth along Z
     * @param maxDeltaY maximum permitted elevation delta across the footprint
     * @return true if the area satisfies buildability constraints
     */
    boolean isAreaBuildCandidate(int originX, int originZ, int width, int depth, int maxDeltaY);
}
