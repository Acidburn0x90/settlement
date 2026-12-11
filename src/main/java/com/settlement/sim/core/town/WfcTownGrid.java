package com.settlement.sim.core.town;

import java.util.List;

/**
 * Immutable solved {@code width x depth} grid of {@link WfcModule} cells where each cell
 * represents a {@value #MODULE_SIZE}×{@value #MODULE_SIZE} block parcel.
 *
 * @param width grid width in modules ({@code >= 3})
 * @param depth grid depth in modules ({@code >= 3})
 * @param stage hierarchy stage this layout was solved for
 * @param seed  deterministic seed used to collapse the grid
 * @param cells row-major ({@code gz * width + gx}) solved modules
 */
public record WfcTownGrid(
        int width,
        int depth,
        SettlementStage stage,
        long seed,
        List<WfcModule> cells
) {

    /** Side length in blocks of each square WFC parcel. */
    public static final int MODULE_SIZE = 5;

    /** Validates dimensions, stage, and cell list invariants. */
    public WfcTownGrid {
        if (width < 3 || depth < 3) {
            throw new IllegalArgumentException("width and depth must be >= 3");
        }
        if (stage == null || cells == null) {
            throw new IllegalArgumentException("stage and cells must not be null");
        }
        int expected = Math.multiplyExact(width, depth);
        if (cells.size() != expected) {
            throw new IllegalArgumentException("cells size must equal width * depth (" + expected + ")");
        }
        for (int i = 0; i < expected; i++) {
            if (cells.get(i) == null) {
                throw new IllegalArgumentException("cells must not contain null modules");
            }
        }
        cells = List.copyOf(cells);
    }

    /**
     * Returns the module placed at grid coordinates {@code (gx, gz)}.
     *
     * @param gx grid X index ({@code 0 <= gx < width})
     * @param gz grid Z index ({@code 0 <= gz < depth})
     * @return solved module at {@code (gx, gz)}
     * @throws IndexOutOfBoundsException if coordinates are outside the grid
     */
    public WfcModule moduleAt(int gx, int gz) {
        if (gx < 0 || gx >= this.width || gz < 0 || gz >= this.depth) {
            throw new IndexOutOfBoundsException("grid index out of bounds: " + gx + "," + gz);
        }
        return this.cells.get(gz * this.width + gx);
    }

    /** @return center parcel X index */
    public int centerX() {
        return this.width / 2;
    }

    /** @return center parcel Z index */
    public int centerZ() {
        return this.depth / 2;
    }

    /** @return total world block width of this grid */
    public int footprintBlocksWidth() {
        return this.width * MODULE_SIZE;
    }

    /** @return total world block depth of this grid */
    public int footprintBlocksDepth() {
        return this.depth * MODULE_SIZE;
    }

    /**
     * Counts occurrences of {@code module} in the grid.
     *
     * @param module target module
     * @return number of matching parcels
     */
    public int countOf(WfcModule module) {
        if (module == null) {
            return 0;
        }
        int count = 0;
        for (int i = 0, n = this.cells.size(); i < n; i++) {
            if (this.cells.get(i) == module) {
                count++;
            }
        }
        return count;
    }
}
