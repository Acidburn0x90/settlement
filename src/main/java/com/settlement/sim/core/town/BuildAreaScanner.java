package com.settlement.sim.core.town;

import java.util.Objects;
import java.util.OptionalInt;

/**
 * Pure-Java 4-neighbor (von Neumann) connected-area scan used to decide whether a rectangular
 * footprint is buildable. A column is reachable from the origin only when every intermediate
 * 4-neighbor step changes surface elevation by at most {@code maxDeltaY}.
 * <p>
 * Uses flat primitive arrays ({@code byte[]}, {@code int[]}) so hot-path scans allocate zero
 * boxed coordinates or node objects.
 */
public final class BuildAreaScanner {

    /** Maximum permitted footprint area ({@code 256x256}) to bound heap and CPU cost. */
    public static final int MAX_FOOTPRINT_AREA = 65_536;

    private static final byte STATE_UNSEEN = 0;
    private static final byte STATE_VISITED = 1;
    private static final byte STATE_UNREACHABLE = 2;

    private static final int[] DX = {1, -1, 0, 0};
    private static final int[] DZ = {0, 0, 1, -1};

    private BuildAreaScanner() {
    }

    /** Supplies the surface Y of a column, or {@link OptionalInt#empty()} when unavailable. */
    @FunctionalInterface
    public interface SurfaceSampler {
        OptionalInt sample(int x, int z);
    }

    /**
     * Returns {@code true} only when every column in the footprint is loaded and reachable from
     * {@code (originX, originZ)} through 4-neighbor steps of at most {@code maxDeltaY} elevation.
     *
     * @param originX   lower X bound (inclusive)
     * @param originZ   lower Z bound (inclusive)
     * @param width     footprint width along X (must be positive)
     * @param depth     footprint depth along Z (must be positive)
     * @param maxDeltaY maximum permitted absolute elevation change per step (non-negative)
     * @param sampler   column surface sampler
     * @return {@code true} if the whole footprint is a connected build candidate
     */
    public static boolean isBuildCandidate(int originX, int originZ, int width, int depth,
                                           int maxDeltaY, SurfaceSampler sampler) {
        Objects.requireNonNull(sampler, "sampler");
        if (width <= 0 || depth <= 0 || maxDeltaY < 0) {
            return false;
        }
        long area = (long) width * depth;
        if (area > MAX_FOOTPRINT_AREA) {
            return false;
        }
        long maxX = (long) originX + width - 1;
        long maxZ = (long) originZ + depth - 1;
        if (maxX < Integer.MIN_VALUE || maxX > Integer.MAX_VALUE
                || maxZ < Integer.MIN_VALUE || maxZ > Integer.MAX_VALUE) {
            return false;
        }

        OptionalInt originHeight = sampler.sample(originX, originZ);
        if (originHeight.isEmpty()) {
            return false;
        }

        int totalCells = (int) area;
        byte[] state = new byte[totalCells];
        int[] heights = new int[totalCells];
        int[] queue = new int[totalCells];
        int head = 0;
        int tail = 0;

        state[0] = STATE_VISITED;
        heights[0] = originHeight.getAsInt();
        queue[tail++] = 0;
        int visitedCount = 1;

        while (head < tail) {
            int idx = queue[head++];
            int lx = idx % width;
            int lz = idx / width;
            int y = heights[idx];

            for (int dir = 0; dir < 4; dir++) {
                int nlx = lx + DX[dir];
                int nlz = lz + DZ[dir];
                if (nlx < 0 || nlx >= width || nlz < 0 || nlz >= depth) {
                    continue;
                }
                int nIdx = nlz * width + nlx;
                byte neighborState = state[nIdx];
                if (neighborState == STATE_VISITED) {
                    continue;
                }
                int ny;
                if (neighborState == STATE_UNREACHABLE) {
                    ny = heights[nIdx];
                } else {
                    OptionalInt sampled = sampler.sample(originX + nlx, originZ + nlz);
                    if (sampled.isEmpty()) {
                        return false;
                    }
                    ny = sampled.getAsInt();
                    heights[nIdx] = ny;
                }
                if (Math.abs((long) ny - y) <= maxDeltaY) {
                    state[nIdx] = STATE_VISITED;
                    queue[tail++] = nIdx;
                    visitedCount++;
                } else {
                    state[nIdx] = STATE_UNREACHABLE;
                }
            }
        }

        return visitedCount == totalCells;
    }
}
