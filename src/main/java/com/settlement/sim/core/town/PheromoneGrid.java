package com.settlement.sim.core.town;

import com.settlement.sim.core.GridPos;

/**
 * Bounded 2D pheromone field used by ant-colony optimisation road planning.
 * <p>
 * Deposits accumulate and are clamped to {@link #MAX_PHEROMONE}; evaporation removes a
 * fraction each planning cycle so abandoned desire lines fade.
 * <p>
 * Pure-Java domain model with zero Minecraft dependencies.
 */
public final class PheromoneGrid {

    /** Maximum pheromone concentration per tile. */
    public static final double MAX_PHEROMONE = 1.0;

    /** Minimum pheromone concentration per tile. */
    public static final double MIN_PHEROMONE = 0.0;

    /** Subnormal threshold below which evaporated pheromone snaps cleanly to zero. */
    private static final double EVAPORATION_FLOOR = 1.0e-12;

    private final int width;
    private final int depth;
    private final double[] cells;

    /**
     * Creates an empty grid.
     *
     * @param width number of columns along X ({@code > 0})
     * @param depth number of columns along Z ({@code > 0})
     * @throws IllegalArgumentException if either dimension is non-positive
     */
    public PheromoneGrid(int width, int depth) {
        if (width <= 0 || depth <= 0) {
            throw new IllegalArgumentException("width and depth must be > 0");
        }
        this.width = width;
        this.depth = depth;
        this.cells = new double[Math.multiplyExact(width, depth)];
    }

    /**
     * Returns the concentration at a column.
     *
     * @param x grid X index
     * @param z grid Z index
     * @return concentration within {@code [0.0, 1.0]}
     * @throws IndexOutOfBoundsException if the column is outside the grid
     */
    public double get(int x, int z) {
        return this.cells[this.index(x, z)];
    }

    /**
     * Returns the concentration at a column, or zero when outside the grid.
     *
     * @param pos column
     * @return concentration, or {@code 0.0} when out of bounds
     */
    public double get(GridPos pos) {
        return this.inBounds(pos) ? this.cells[this.index(pos.x(), pos.z())] : 0.0;
    }

    /**
     * Deposits pheromone on a column, clamping to the maximum.
     *
     * @param x      grid X index
     * @param z      grid Z index
     * @param amount non-negative finite deposit
     * @throws IndexOutOfBoundsException if the column is outside the grid
     * @throws IllegalArgumentException  if {@code amount} is negative or non-finite
     */
    public void deposit(int x, int z, double amount) {
        if (!Double.isFinite(amount) || amount < 0.0) {
            throw new IllegalArgumentException("amount must be finite and >= 0.0");
        }
        int index = this.index(x, z);
        this.cells[index] = Math.clamp(this.cells[index] + amount, MIN_PHEROMONE, MAX_PHEROMONE);
    }

    /**
     * Deposits pheromone on a column when it is inside the grid.
     *
     * @param pos    column
     * @param amount non-negative finite deposit
     * @throws IllegalArgumentException if {@code amount} is negative or non-finite
     */
    public void deposit(GridPos pos, double amount) {
        if (!Double.isFinite(amount) || amount < 0.0) {
            throw new IllegalArgumentException("amount must be finite and >= 0.0");
        }
        if (this.inBounds(pos)) {
            int index = this.index(pos.x(), pos.z());
            this.cells[index] = Math.clamp(this.cells[index] + amount, MIN_PHEROMONE, MAX_PHEROMONE);
        }
    }

    /**
     * Evaporates a fraction of every tile, snapping subnormal residue to zero.
     *
     * @param rate fraction to remove ({@code 0.0..1.0})
     * @throws IllegalArgumentException if {@code rate} is outside {@code [0.0, 1.0]}
     */
    public void evaporate(double rate) {
        if (!Double.isFinite(rate) || rate < 0.0 || rate > 1.0) {
            throw new IllegalArgumentException("rate must be finite within [0.0, 1.0]");
        }
        double retain = 1.0 - rate;
        for (int i = 0; i < this.cells.length; i++) {
            double updated = this.cells[i] * retain;
            this.cells[i] = updated < EVAPORATION_FLOOR ? MIN_PHEROMONE : updated;
        }
    }

    /** @return maximum concentration currently present */
    public double max() {
        double max = MIN_PHEROMONE;
        for (double value : this.cells) {
            max = Math.max(max, value);
        }
        return max;
    }

    /** @return sum of all concentrations */
    public double total() {
        double total = 0.0;
        for (double value : this.cells) {
            total += value;
        }
        return total;
    }

    /** @return grid width */
    public int width() {
        return this.width;
    }

    /** @return grid depth */
    public int depth() {
        return this.depth;
    }

    /**
     * Checks whether a column lies inside the grid.
     *
     * @param pos column
     * @return {@code true} when both indices are in range
     */
    public boolean inBounds(GridPos pos) {
        return pos != null && pos.x() >= 0 && pos.x() < this.width && pos.z() >= 0 && pos.z() < this.depth;
    }

    /**
     * Returns the strongest column, breaking ties by scan order.
     *
     * @return strongest column, or {@code null} when the grid is empty
     */
    public GridPos strongest() {
        double best = MIN_PHEROMONE;
        int bestX = -1;
        int bestZ = -1;
        for (int z = 0; z < this.depth; z++) {
            int rowOffset = z * this.width;
            for (int x = 0; x < this.width; x++) {
                double value = this.cells[rowOffset + x];
                if (value > best) {
                    best = value;
                    bestX = x;
                    bestZ = z;
                }
            }
        }
        return bestX < 0 ? null : new GridPos(bestX, bestZ);
    }

    private int index(int x, int z) {
        if (x < 0 || x >= this.width || z < 0 || z >= this.depth) {
            throw new IndexOutOfBoundsException("column outside grid: " + x + "," + z);
        }
        return z * this.width + x;
    }
}
