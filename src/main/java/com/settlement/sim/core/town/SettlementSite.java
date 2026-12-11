package com.settlement.sim.core.town;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

/**
 * Immutable spatial anchor pairing a {@link Settlement} ID with its world center,
 * solved {@link WfcTownGrid}, per-parcel terrain elevations, and water-cell flags.
 *
 * @param settlementId owning settlement UUID
 * @param centerX      center world X coordinate
 * @param centerY      center parcel ground surface Y coordinate
 * @param centerZ      center world Z coordinate
 * @param grid         solved modular town layout
 * @param cellHeights  row-major per-parcel ground surface Y ({@code width * depth})
 * @param waterCells   row-major per-parcel surface water flags ({@code width * depth})
 */
public record SettlementSite(
        UUID settlementId,
        int centerX,
        int centerY,
        int centerZ,
        WfcTownGrid grid,
        List<Integer> cellHeights,
        List<Boolean> waterCells
) {

    /**
     * Backward-compatible flat-terrain constructor defaulting every parcel to {@code centerY}
     * and dry land.
     *
     * @param settlementId owning settlement UUID
     * @param centerX      center world X coordinate
     * @param centerY      ground surface Y coordinate
     * @param centerZ      center world Z coordinate
     * @param grid         solved modular town layout
     */
    public SettlementSite(UUID settlementId, int centerX, int centerY, int centerZ, WfcTownGrid grid) {
        this(settlementId, centerX, centerY, centerZ, grid, List.of(), List.of());
    }

    /** Validates invariants and fills default flat/dry metadata when omitted. */
    public SettlementSite {
        if (settlementId == null || grid == null) {
            throw new IllegalArgumentException("settlementId and grid must not be null");
        }
        int total = Math.multiplyExact(grid.width(), grid.depth());
        if (cellHeights == null || cellHeights.isEmpty()) {
            cellHeights = Collections.nCopies(total, centerY);
        } else {
            if (cellHeights.size() != total) {
                throw new IllegalArgumentException("cellHeights size must equal grid width * depth (" + total + ")");
            }
            List<Integer> copy = new ArrayList<>(total);
            for (int i = 0; i < total; i++) {
                Integer h = cellHeights.get(i);
                if (h == null) {
                    throw new IllegalArgumentException("cellHeights must not contain null entries");
                }
                copy.add(h);
            }
            cellHeights = List.copyOf(copy);
        }
        if (waterCells == null || waterCells.isEmpty()) {
            waterCells = Collections.nCopies(total, Boolean.FALSE);
        } else {
            if (waterCells.size() != total) {
                throw new IllegalArgumentException("waterCells size must equal grid width * depth (" + total + ")");
            }
            List<Boolean> copy = new ArrayList<>(total);
            for (int i = 0; i < total; i++) {
                Boolean w = waterCells.get(i);
                if (w == null) {
                    throw new IllegalArgumentException("waterCells must not contain null entries");
                }
                copy.add(w);
            }
            waterCells = List.copyOf(copy);
        }
    }

    /**
     * Returns the ground surface elevation for parcel {@code (gx, gz)}.
     *
     * @param gx grid X index
     * @param gz grid Z index
     * @return parcel ground Y coordinate
     */
    public int cellY(int gx, int gz) {
        if (gx < 0 || gx >= this.grid.width() || gz < 0 || gz >= this.grid.depth()) {
            throw new IndexOutOfBoundsException("grid index out of bounds: " + gx + "," + gz);
        }
        return this.cellHeights.get(gz * this.grid.width() + gx);
    }

    /**
     * Returns whether parcel {@code (gx, gz)} spans surface water.
     *
     * @param gx grid X index
     * @param gz grid Z index
     * @return {@code true} if water parcel
     */
    public boolean isWaterCell(int gx, int gz) {
        if (gx < 0 || gx >= this.grid.width() || gz < 0 || gz >= this.grid.depth()) {
            throw new IndexOutOfBoundsException("grid index out of bounds: " + gx + "," + gz);
        }
        return this.waterCells.get(gz * this.grid.width() + gx);
    }

    /**
     * Computes squared horizontal Euclidean distance from the site center to {@code (x, z)}.
     *
     * @param x world X coordinate
     * @param z world Z coordinate
     * @return squared horizontal distance in blocks
     */
    public long horizontalDistanceSquared(int x, int z) {
        long dx = (long) this.centerX - x;
        long dz = (long) this.centerZ - z;
        return dx * dx + dz * dz;
    }

    /**
     * Returns whether {@code (x, z)} falls inside the site's horizontal footprint.
     *
     * @param x world X coordinate
     * @param z world Z coordinate
     * @return {@code true} when inside the grid footprint
     */
    public boolean containsHorizontal(int x, int z) {
        int halfW = this.grid.footprintBlocksWidth() / 2;
        int halfD = this.grid.footprintBlocksDepth() / 2;
        int minX = this.centerX - halfW;
        int minZ = this.centerZ - halfD;
        return x >= minX && x < minX + this.grid.footprintBlocksWidth()
                && z >= minZ && z < minZ + this.grid.footprintBlocksDepth();
    }

    /**
     * Returns a copy of this site with an updated {@link WfcTownGrid}, using flat/dry defaults
     * if dimensions changed.
     *
     * @param nextGrid evolved town grid
     * @return updated site sharing the same coordinates and ID
     */
    public SettlementSite withGrid(WfcTownGrid nextGrid) {
        if (nextGrid == null) {
            throw new IllegalArgumentException("nextGrid must not be null");
        }
        if (nextGrid.width() == this.grid.width() && nextGrid.depth() == this.grid.depth()) {
            return new SettlementSite(
                    this.settlementId, this.centerX, this.centerY, this.centerZ,
                    nextGrid, this.cellHeights, this.waterCells);
        }
        return new SettlementSite(this.settlementId, this.centerX, this.centerY, this.centerZ, nextGrid);
    }

    /**
     * Returns a copy of this site with an updated {@link WfcTownGrid} and newly sampled terrain data.
     *
     * @param nextGrid        evolved town grid
     * @param nextCellHeights sampled parcel ground heights
     * @param nextWaterCells  sampled parcel water flags
     * @return updated site
     */
    public SettlementSite withGridAndTerrain(
            WfcTownGrid nextGrid, List<Integer> nextCellHeights, List<Boolean> nextWaterCells) {
        return new SettlementSite(
                this.settlementId, this.centerX, this.centerY, this.centerZ,
                nextGrid, nextCellHeights, nextWaterCells);
    }
}
