package com.settlement.sim.core.town;

import com.settlement.sim.core.IntPos;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashSet;
import java.util.Objects;
import java.util.Set;

/**
 * Bounded 6-neighbor (3D von Neumann) flood-fill validating that a doorway opens into an
 * enclosed, habitable room.
 * <p>
 * A room is valid when the flood-fill from the door reaches only loaded air blocks, never an
 * unloaded cell, and does not exceed {@link #DEFAULT_MAX_AIR_BLOCKS} air blocks (which would
 * indicate a leak to the open world).
 * <p>
 * Pure-Java domain model with zero Minecraft dependencies.
 */
public final class RoomValidator {

    /** Maximum number of air blocks a valid single room may contain. */
    public static final int DEFAULT_MAX_AIR_BLOCKS = 512;

    /** Six cardinal neighbor offsets. */
    private static final int[][] OFFSETS = {
            {1, 0, 0}, {-1, 0, 0},
            {0, 1, 0}, {0, -1, 0},
            {0, 0, 1}, {0, 0, -1}
    };

    private RoomValidator() {
    }

    /** Classification of a single voxel sampled during validation. */
    public enum Cell {
        /** Traversable air block belonging to the room volume. */
        AIR,
        /** Solid block that bounds the room. */
        SOLID,
        /** Chunk not loaded or outside world bounds; validation cannot continue. */
        UNLOADED
    }

    /** Outcome of a bounded room flood-fill. */
    public enum Status {
        /** Closed room within the air-block budget. */
        VALID,
        /** Air budget exceeded, so the room leaks into the open world. */
        TOO_LARGE,
        /** Flood-fill touched an unloaded column. */
        UNLOADED,
        /** Door position itself is not air. */
        NOT_AIR
    }

    /**
     * Immutable validation outcome.
     *
     * @param status    terminal {@link Status}
     * @param airBlocks number of distinct air blocks visited
     * @param truncated {@code true} when the search stopped at the air-block budget
     */
    public record Result(Status status, int airBlocks, boolean truncated) {
        /** @return {@code true} only when the room is enclosed and within budget */
        public boolean valid() {
            return this.status == Status.VALID;
        }
    }

    /** Supplies the voxel classification for a coordinate. */
    @FunctionalInterface
    public interface CellSampler {
        /**
         * Classifies one voxel.
         *
         * @param x world X coordinate
         * @param y world Y coordinate
         * @param z world Z coordinate
         * @return {@link Cell} classification
         */
        Cell sample(int x, int y, int z);
    }

    /**
     * Validates the room reachable from {@code door} using the default air budget.
     *
     * @param door    doorway air position
     * @param sampler voxel classifier
     * @return immutable {@link Result}
     */
    public static Result validate(IntPos door, CellSampler sampler) {
        return validate(door, DEFAULT_MAX_AIR_BLOCKS, sampler);
    }

    /**
     * Validates the room reachable from {@code door}.
     *
     * @param door          doorway air position
     * @param maxAirBlocks  maximum permitted room volume ({@code > 0})
     * @param sampler       voxel classifier
     * @return immutable {@link Result}
     * @throws NullPointerException     if {@code door} or {@code sampler} is {@code null}
     * @throws IllegalArgumentException if {@code maxAirBlocks <= 0}
     */
    public static Result validate(IntPos door, int maxAirBlocks, CellSampler sampler) {
        Objects.requireNonNull(door, "door");
        Objects.requireNonNull(sampler, "sampler");
        if (maxAirBlocks <= 0) {
            throw new IllegalArgumentException("maxAirBlocks must be > 0");
        }

        if (sampler.sample(door.x(), door.y(), door.z()) != Cell.AIR) {
            return new Result(Status.NOT_AIR, 0, false);
        }

        Set<IntPos> seen = new HashSet<>();
        Deque<IntPos> queue = new ArrayDeque<>();
        seen.add(door);
        queue.add(door);
        int airCount = 1;
        boolean touchedUnloaded = false;

        while (!queue.isEmpty()) {
            IntPos current = queue.removeFirst();
            for (int[] offset : OFFSETS) {
                long nx = (long) current.x() + offset[0];
                long ny = (long) current.y() + offset[1];
                long nz = (long) current.z() + offset[2];
                if (nx < Integer.MIN_VALUE || nx > Integer.MAX_VALUE
                        || ny < Integer.MIN_VALUE || ny > Integer.MAX_VALUE
                        || nz < Integer.MIN_VALUE || nz > Integer.MAX_VALUE) {
                    touchedUnloaded = true;
                    continue;
                }
                IntPos neighbor = new IntPos((int) nx, (int) ny, (int) nz);
                if (!seen.add(neighbor)) {
                    continue;
                }
                Cell cell = sampler.sample(neighbor.x(), neighbor.y(), neighbor.z());
                if (cell == Cell.UNLOADED) {
                    touchedUnloaded = true;
                } else if (cell == Cell.AIR) {
                    airCount++;
                    if (airCount > maxAirBlocks) {
                        return new Result(Status.TOO_LARGE, maxAirBlocks, true);
                    }
                    queue.addLast(neighbor);
                }
            }
        }

        if (touchedUnloaded) {
            return new Result(Status.UNLOADED, airCount, false);
        }
        return new Result(Status.VALID, airCount, false);
    }
}
