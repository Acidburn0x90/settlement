package com.settlement.sim.core.town;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Pure-Java generator for sparse perimeter markers used by the debug build-footprint wand. */
public final class FootprintMarkers {

    private FootprintMarkers() {
    }

    /**
     * Returns unique {@code (x, z)} markers along the rectangle perimeter. The four corners are
     * always included; intermediate perimeter points are spaced by {@code step} columns/rows.
     *
     * @param originX lower X bound (inclusive)
     * @param originZ lower Z bound (inclusive)
     * @param width   footprint width (positive)
     * @param depth   footprint depth (positive)
     * @param step    spacing between intermediate perimeter markers (positive)
     * @return ordered, deduplicated perimeter markers
     */
    public static List<int[]> outline(int originX, int originZ, int width, int depth, int step) {
        if (width <= 0 || depth <= 0 || step <= 0) {
            throw new IllegalArgumentException("width, depth and step must be positive");
        }
        long maxX = (long) originX + width - 1;
        long maxZ = (long) originZ + depth - 1;
        if (maxX < Integer.MIN_VALUE || maxX > Integer.MAX_VALUE
                || maxZ < Integer.MIN_VALUE || maxZ > Integer.MAX_VALUE) {
            throw new IllegalArgumentException("footprint coordinates overflow int range");
        }

        List<int[]> markers = new ArrayList<>();
        Set<Long> seen = new HashSet<>();
        add(markers, seen, originX, originZ);
        add(markers, seen, maxX, originZ);
        add(markers, seen, originX, maxZ);
        add(markers, seen, maxX, maxZ);
        for (long x = (long) originX + step; x < maxX; x += step) {
            add(markers, seen, x, originZ);
            add(markers, seen, x, maxZ);
        }
        for (long z = (long) originZ + step; z < maxZ; z += step) {
            add(markers, seen, originX, z);
            add(markers, seen, maxX, z);
        }
        return markers;
    }

    private static void add(List<int[]> markers, Set<Long> seen, long x, long z) {
        long key = (x << 32) ^ (z & 0xffff_ffffL);
        if (seen.add(key)) {
            markers.add(new int[]{(int) x, (int) z});
        }
    }
}
