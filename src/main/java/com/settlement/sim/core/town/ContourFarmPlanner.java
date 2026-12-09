package com.settlement.sim.core.town;

import com.settlement.sim.core.GridPos;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.OptionalInt;
import java.util.Set;

/**
 * Contour-hugging farm flood-fill.
 * <p>
 * Expands a farm from a seed column across 4-neighbors whose surface elevation differs from the
 * seed by at most {@code maxDeltaY}. This keeps fields on a single contour band and avoids
 * terracing cliffs.
 * <p>
 * Pure-Java domain model with zero Minecraft dependencies.
 */
public final class ContourFarmPlanner {

    private static final int[][] OFFSETS = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};

    private ContourFarmPlanner() {
    }

    /** Supplies column surface height, empty when unloaded/out of bounds. */
    @FunctionalInterface
    public interface HeightSampler {
        /**
         * Samples a column height.
         *
         * @param x world X coordinate
         * @param z world Z coordinate
         * @return surface Y, or empty when unavailable
         */
        OptionalInt sample(int x, int z);
    }

    /**
     * Contour farm footprint.
     *
     * @param cells     included columns, west-to-east then north-to-south
     * @param truncated {@code true} when {@code maxArea} stopped the expansion
     */
    public record FarmPlan(List<GridPos> cells, boolean truncated) {
        /** Defensively copies the cell list. */
        public FarmPlan {
            cells = List.copyOf(cells);
        }
    }

    /**
     * Flood-fills a contour farm from {@code seed}.
     *
     * @param seed      seed column
     * @param sampler   surface height sampler
     * @param maxArea   maximum number of cells ({@code > 0})
     * @param maxDeltaY maximum elevation difference from the seed ({@code >= 0})
     * @return immutable {@link FarmPlan}
     * @throws NullPointerException     if {@code seed} or {@code sampler} is {@code null}
     * @throws IllegalArgumentException if {@code maxArea <= 0} or {@code maxDeltaY < 0}
     */
    public static FarmPlan plan(GridPos seed, HeightSampler sampler, int maxArea, int maxDeltaY) {
        Objects.requireNonNull(seed, "seed");
        Objects.requireNonNull(sampler, "sampler");
        if (maxArea <= 0) {
            throw new IllegalArgumentException("maxArea must be > 0");
        }
        if (maxDeltaY < 0) {
            throw new IllegalArgumentException("maxDeltaY must be >= 0");
        }

        OptionalInt seedHeight = sampler.sample(seed.x(), seed.z());
        if (seedHeight.isEmpty()) {
            return new FarmPlan(List.of(), false);
        }
        long targetY = seedHeight.getAsInt();

        List<GridPos> cells = new ArrayList<>(Math.min(maxArea, 256));
        Set<GridPos> visited = new HashSet<>();
        Deque<GridPos> queue = new ArrayDeque<>();
        visited.add(seed);
        cells.add(seed);
        queue.add(seed);
        boolean truncated = false;

        outer:
        while (!queue.isEmpty()) {
            GridPos current = queue.removeFirst();
            for (int[] offset : OFFSETS) {
                long nx = (long) current.x() + offset[0];
                long nz = (long) current.z() + offset[1];
                if (nx < Integer.MIN_VALUE || nx > Integer.MAX_VALUE
                        || nz < Integer.MIN_VALUE || nz > Integer.MAX_VALUE) {
                    continue;
                }
                GridPos neighbor = new GridPos((int) nx, (int) nz);
                if (!visited.add(neighbor)) {
                    continue;
                }
                OptionalInt height = sampler.sample(neighbor.x(), neighbor.z());
                if (height.isEmpty()) {
                    continue;
                }
                long delta = Math.abs((long) height.getAsInt() - targetY);
                if (delta <= maxDeltaY) {
                    if (cells.size() >= maxArea) {
                        truncated = true;
                        break outer;
                    }
                    cells.add(neighbor);
                    queue.addLast(neighbor);
                }
            }
        }

        cells.sort(Comparator.naturalOrder());
        return new FarmPlan(Collections.unmodifiableList(cells), truncated);
    }
}
