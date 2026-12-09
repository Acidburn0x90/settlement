package com.settlement.mc.adapter;

import com.settlement.sim.core.town.BuildAreaScanner;
import com.settlement.sim.core.town.ColumnSlope;
import com.settlement.sim.core.town.TerrainScannerPort;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;

import java.util.Optional;
import java.util.OptionalInt;

/**
 * Adapter implementing {@link TerrainScannerPort} to bridge domain terrain queries
 * with Minecraft's voxel world.
 * <p>
 * <b>Engine Safeguards:</b>
 * <ul>
 *   <li>Always guard world access/mutations with {@code level instanceof ServerLevel}.</li>
 *   <li>Guard unloaded chunks ({@code ServerChunkCache#hasChunk}) and world bounds before calling {@code getHeight}.</li>
 *   <li>Always pass flag {@code 3} ({@code Block.UPDATE_ALL}) to {@code Level#setBlock(BlockPos, BlockState, int)}.</li>
 * </ul>
 */
public class VoxelWorldAdapter implements TerrainScannerPort {

    /** Inclusive minimum X/Z world coordinate in Minecraft. */
    public static final int MIN_WORLD_COORD = -30_000_000;

    /** Exclusive maximum X/Z world coordinate in Minecraft (matches {@code Level#getHeight}). */
    public static final int MAX_WORLD_COORD = 30_000_000;

    @FunctionalInterface
    interface HeightSampler {
        OptionalInt sampleSurfaceY(int x, int z);
    }

    private final ServerLevel serverLevel;
    private final HeightSampler heightSampler;
    private final HeightSampler buildableSampler;

    /**
     * Creates a terrain adapter bound to an authoritative {@link ServerLevel}.
     *
     * @param level world instance (must be a non-null {@link ServerLevel})
     * @throws IllegalArgumentException if {@code level} is {@code null} or not a {@link ServerLevel}
     */
    public VoxelWorldAdapter(Level level) {
        if (!(level instanceof ServerLevel server)) {
            throw new IllegalArgumentException("VoxelWorldAdapter requires a non-null ServerLevel");
        }
        this.serverLevel = server;
        this.heightSampler = (x, z) -> sampleServerSurfaceY(server, x, z);
        this.buildableSampler = (x, z) -> sampleServerBuildableSurfaceY(server, x, z);
    }

    /**
     * Package-private seam constructor for deterministic JUnit 5 terrain tests without booting Minecraft.
     *
     * @param heightSampler column surface Y sampler returning {@link OptionalInt#empty()} when unloaded/void
     * @throws IllegalArgumentException if {@code heightSampler} is {@code null}
     */
    VoxelWorldAdapter(HeightSampler heightSampler) {
        this(heightSampler, heightSampler);
    }

    /**
     * Package-private seam constructor allowing tests to supply separate buildable-surface filtering.
     *
     * @param heightSampler    column surface Y sampler
     * @param buildableSampler buildable surface Y sampler (empty when liquid/non-buildable/unloaded)
     * @throws IllegalArgumentException if either sampler is {@code null}
     */
    VoxelWorldAdapter(HeightSampler heightSampler, HeightSampler buildableSampler) {
        if (heightSampler == null || buildableSampler == null) {
            throw new IllegalArgumentException("heightSampler and buildableSampler must not be null");
        }
        this.serverLevel = null;
        this.heightSampler = heightSampler;
        this.buildableSampler = buildableSampler;
    }

    /**
     * Checks whether {@code (x, z)} lies inside Minecraft's valid horizontal world bounds
     * ({@code [-30_000_000, 30_000_000)}). Accepts {@code long} coordinates to prevent {@code int}
     * wraparound when offsetting near {@link Integer#MIN_VALUE} or {@link Integer#MAX_VALUE}.
     *
     * @param x world X coordinate
     * @param z world Z coordinate
     * @return {@code true} if strictly within horizontal world bounds
     */
    static boolean isWithinWorldBounds(long x, long z) {
        return x >= MIN_WORLD_COORD && x < MAX_WORLD_COORD
                && z >= MIN_WORLD_COORD && z < MAX_WORLD_COORD;
    }

    private static boolean isChunkLoaded(ServerLevel serverLevel, int x, int z) {
        return serverLevel.getChunkSource().hasChunk(
                SectionPos.blockToSectionCoord(x),
                SectionPos.blockToSectionCoord(z)
        );
    }

    private static OptionalInt sampleServerSurfaceY(ServerLevel serverLevel, int x, int z) {
        // Guard bounds and chunk presence first: Level#getHeight silently returns minY on unloaded chunks.
        if (!isWithinWorldBounds(x, z) || !isChunkLoaded(serverLevel, x, z)) {
            return OptionalInt.empty();
        }
        // MC 26.1 Level#getHeight returns firstAvailable (air block above surface); subtract 1 for surface block Y.
        int surfaceY = serverLevel.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z) - 1;
        if (surfaceY < serverLevel.getMinY()) {
            return OptionalInt.empty();
        }
        return OptionalInt.of(surfaceY);
    }

    private static OptionalInt sampleServerBuildableSurfaceY(ServerLevel serverLevel, int x, int z) {
        OptionalInt surface = sampleServerSurfaceY(serverLevel, x, z);
        if (surface.isEmpty()) {
            return OptionalInt.empty();
        }
        int surfaceY = surface.getAsInt();
        BlockState state = serverLevel.getBlockState(new BlockPos(x, surfaceY, z));
        if (!isBuildableSurface(state)) {
            return OptionalInt.empty();
        }
        return surface;
    }

    private static boolean isBuildableSurface(BlockState state) {
        return state.getFluidState().isEmpty()
                && !state.is(BlockTags.LOGS)
                && !state.is(BlockTags.LEAVES)
                && !state.is(BlockTags.FIRE)
                && !state.is(BlockTags.CAMPFIRES)
                && !state.is(BlockTags.ICE)
                && !state.is(BlockTags.BEDS)
                && !state.is(BlockTags.DOORS)
                && !state.is(BlockTags.CROPS);
    }

    /**
     * Safely samples the surface block Y for {@code (x, z)}, returning {@link OptionalInt#empty()} if out of
     * bounds, unloaded, or void.
     *
     * @param x world X coordinate
     * @param z world Z coordinate
     * @return surface block Y coordinate, or empty if unavailable
     */
    protected OptionalInt sampleColumnSurfaceY(int x, int z) {
        if (!isWithinWorldBounds(x, z)) {
            return OptionalInt.empty();
        }
        return this.heightSampler.sampleSurfaceY(x, z);
    }

    /**
     * Safely samples the surface block Y for build-area evaluation, returning
     * {@link OptionalInt#empty()} when out of bounds, unloaded, void, liquid, or non-buildable.
     *
     * @param x world X coordinate
     * @param z world Z coordinate
     * @return buildable surface block Y coordinate, or empty if unbuildable/unavailable
     */
    protected OptionalInt sampleBuildableSurfaceY(int x, int z) {
        if (!isWithinWorldBounds(x, z)) {
            return OptionalInt.empty();
        }
        return this.buildableSampler.sampleSurfaceY(x, z);
    }

    /**
     * Safely samples a neighbor column offset by {@code (dx, dz)} using widened {@code long} addition
     * before bounds checking to prevent {@code int} wraparound.
     *
     * @param x  center X coordinate
     * @param z  center Z coordinate
     * @param dx X offset
     * @param dz Z offset
     * @return neighbor surface block Y coordinate, or empty if out of bounds/unloaded/void
     */
    protected OptionalInt sampleNeighborSurfaceY(int x, int z, int dx, int dz) {
        long nx = (long) x + dx;
        long nz = (long) z + dz;
        if (!isWithinWorldBounds(nx, nz)) {
            return OptionalInt.empty();
        }
        return this.heightSampler.sampleSurfaceY((int) nx, (int) nz);
    }

    /**
     * Scans surface elevation and local slope gradient at {@code (x, z)} using the
     * Zevenbergen &amp; Thorne (1987) 4-neighbor finite-difference estimator with one-sided
     * boundary fallback:
     * <ol>
     *   <li>Sample center elevation via {@link #sampleColumnSurfaceY(int, int)}; return
     *       {@link Optional#empty()} immediately without querying neighbors if absent.</li>
     *   <li>Sample cardinal neighbors East {@code (+1, 0)}, West {@code (-1, 0)},
     *       South {@code (0, +1)}, and North {@code (0, -1)} via
     *       {@link #sampleNeighborSurfaceY(int, int, int, int)}.</li>
     *   <li>For each axis {@code (neg, center, pos)} compute partial derivative {@code g}:
     *     <ul>
     *       <li>Both loaded: {@code ((double) pos - (double) neg) / 2.0} (cast to {@code double} before subtracting to prevent {@code int} overflow)</li>
     *       <li>Only {@code pos} loaded: {@code (double) pos - (double) center}</li>
     *       <li>Only {@code neg} loaded: {@code (double) center - (double) neg}</li>
     *       <li>Neither loaded: {@code 0.0}</li>
     *     </ul>
     *   </li>
     *   <li>Combine axes as {@code Math.hypot(gx, gz)} and return {@code Optional.of(new ColumnSlope(centerY, Math.hypot(gx, gz)))}.</li>
     * </ol>
     *
     * @param x world X coordinate
     * @param z world Z coordinate
     * @return {@link Optional} containing {@link ColumnSlope}, or {@link Optional#empty()} if center is unloaded/void/out-of-bounds
     */
    @Override
    public Optional<ColumnSlope> scanColumnSlope(int x, int z) {
        OptionalInt center = this.sampleColumnSurfaceY(x, z);
        if (center.isEmpty()) {
            return Optional.empty();
        }
        int centerY = center.getAsInt();
        OptionalInt east = this.sampleNeighborSurfaceY(x, z, 1, 0);
        OptionalInt west = this.sampleNeighborSurfaceY(x, z, -1, 0);
        OptionalInt south = this.sampleNeighborSurfaceY(x, z, 0, 1);
        OptionalInt north = this.sampleNeighborSurfaceY(x, z, 0, -1);

        double gx = axisGradient(west, centerY, east);
        double gz = axisGradient(north, centerY, south);
        return Optional.of(new ColumnSlope(centerY, Math.hypot(gx, gz)));
    }

    /**
     * Computes one axis partial derivative using a central difference when both neighbors are loaded,
     * a one-sided difference when exactly one is loaded, and zero when neither is loaded. All arithmetic
     * is widened to {@code double} before subtraction to avoid {@code int} overflow at extreme heights.
     */
    private static double axisGradient(OptionalInt neg, int centerY, OptionalInt pos) {
        if (pos.isPresent() && neg.isPresent()) {
            return ((double) pos.getAsInt() - (double) neg.getAsInt()) / 2.0;
        }
        if (pos.isPresent()) {
            return (double) pos.getAsInt() - (double) centerY;
        }
        if (neg.isPresent()) {
            return (double) centerY - (double) neg.getAsInt();
        }
        return 0.0;
    }

    @Override
    public boolean isAreaBuildCandidate(int originX, int originZ, int width, int depth, int maxDeltaY) {
        return BuildAreaScanner.isBuildCandidate(
                originX, originZ, width, depth, maxDeltaY, this::sampleBuildableSurfaceY);
    }
}
