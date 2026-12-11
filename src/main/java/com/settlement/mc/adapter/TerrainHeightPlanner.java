package com.settlement.mc.adapter;

import com.settlement.sim.core.town.SettlementSite;
import com.settlement.sim.core.town.SettlementStage;
import com.settlement.sim.core.town.WfcTownGrid;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Samples natural terrain elevations and river/lake water presence for every {@code 5x5} parcel
 * of a settlement grid, smoothing parcel elevations radially so towns drape across hillsides
 * and route bridges over water instead of flattening the landscape into a single plane.
 */
public final class TerrainHeightPlanner {

    /** Maximum vertical step between adjacent parcels to keep staircases walkable. */
    public static final int MAX_PARCEL_STEP = 2;

    /** Maximum total vertical excursion from the settlement center. */
    public static final int MAX_OFFSET_FROM_CENTER = 10;

    /** Fraction of sampled columns in a 5x5 parcel that must be water to trigger bridges/docks. */
    private static final int WATER_COLUMN_THRESHOLD = 9;

    private TerrainHeightPlanner() {
    }

    /**
     * Sampled terrain profile for a {@code width x depth} WFC module grid.
     *
     * @param cellHeights row-major parcel ground surface Y coordinates
     * @param waterCells  row-major parcel water flags (as list for {@link SettlementSite})
     * @param waterMask   primitive boolean copy for {@code WfcTownSolver}
     */
    public record SampledTerrain(
            List<Integer> cellHeights,
            List<Boolean> waterCells,
            boolean[] waterMask
    ) {}

    /**
     * Result of probing a single {@code (x, z)} column for natural ground vs. water.
     *
     * @param surfaceY ground or water surface Y
     * @param isWater  {@code true} when surface is water/liquid
     * @param valid    {@code false} when chunk is unloaded or out of bounds
     */
    public record ColumnProbe(int surfaceY, boolean isWater, boolean valid) {}

    /**
     * Samples parcel heights and water masks for a grid of size {@code width x depth} centered at
     * {@code (centerX, centerY, centerZ)}, preserving already-built inner parcel heights from
     * {@code previousSite} when evolving.
     *
     * @param level        authoritative server level
     * @param centerX      settlement center world X
     * @param centerY      settlement center ground Y
     * @param centerZ      settlement center world Z
     * @param width        target grid width in modules
     * @param depth        target grid depth in modules
     * @param stage        target settlement stage
     * @param previousSite previous site if evolving (may be {@code null} on initial founding)
     * @return smoothed terrain heights and water mask
     */
    public static SampledTerrain sampleGrid(
            ServerLevel level,
            int centerX,
            int centerY,
            int centerZ,
            int width,
            int depth,
            SettlementStage stage,
            SettlementSite previousSite
    ) {
        int total = width * depth;
        int[] heights = new int[total];
        boolean[] water = new boolean[total];
        boolean[] locked = new boolean[total];

        int cx = width / 2;
        int cz = depth / 2;
        int originX = centerX - (width * WfcTownGrid.MODULE_SIZE) / 2;
        int originZ = centerZ - (depth * WfcTownGrid.MODULE_SIZE) / 2;

        // 1. Preserve existing inner heights from previousSite so built houses never jump vertically.
        if (previousSite != null) {
            WfcTownGrid prevGrid = previousSite.grid();
            int offsetX = cx - prevGrid.centerX();
            int offsetZ = cz - prevGrid.centerZ();
            for (int pz = 0; pz < prevGrid.depth(); pz++) {
                for (int px = 0; px < prevGrid.width(); px++) {
                    int gx = px + offsetX;
                    int gz = pz + offsetZ;
                    if (gx >= 0 && gx < width && gz >= 0 && gz < depth) {
                        int idx = gz * width + gx;
                        heights[idx] = previousSite.cellY(px, pz);
                        water[idx] = previousSite.isWaterCell(px, pz);
                        locked[idx] = true;
                    }
                }
            }
        }

        // 2. Sample raw terrain for every unlocked parcel (skipping trees/leaves/plants).
        int[] colSamples = new int[25];
        for (int gz = 0; gz < depth; gz++) {
            for (int gx = 0; gx < width; gx++) {
                int idx = gz * width + gx;
                if (locked[idx]) {
                    continue;
                }
                int cellOriginX = originX + gx * WfcTownGrid.MODULE_SIZE;
                int cellOriginZ = originZ + gz * WfcTownGrid.MODULE_SIZE;
                int validCount = 0;
                int waterCount = 0;
                int waterSumY = 0;

                for (int lx = 0; lx < WfcTownGrid.MODULE_SIZE; lx++) {
                    for (int lz = 0; lz < WfcTownGrid.MODULE_SIZE; lz++) {
                        ColumnProbe probe = probeNaturalSurface(level, cellOriginX + lx, cellOriginZ + lz);
                        if (!probe.valid()) {
                            continue;
                        }
                        if (probe.isWater()) {
                            waterCount++;
                            waterSumY += probe.surfaceY();
                        } else {
                            colSamples[validCount++] = probe.surfaceY();
                        }
                    }
                }

                if (waterCount >= WATER_COLUMN_THRESHOLD && !(gx == cx && gz == cz)) {
                    water[idx] = true;
                    heights[idx] = Math.round((float) waterSumY / waterCount);
                } else if (validCount > 0) {
                    Arrays.sort(colSamples, 0, validCount);
                    heights[idx] = colSamples[validCount / 2];
                } else {
                    heights[idx] = centerY;
                }
            }
        }

        // 3. Anchor center parcel (and 3x3 cathedral plaza in CITY/REGION) cleanly at centerY.
        heights[cz * width + cx] = centerY;
        water[cz * width + cx] = false;
        locked[cz * width + cx] = true;

        boolean monumentCathedral = stage.ordinal() >= SettlementStage.CITY.ordinal()
                && width >= 7 && depth >= 7;
        if (monumentCathedral) {
            for (int dz = -1; dz <= 1; dz++) {
                for (int dx = -1; dx <= 1; dx++) {
                    int idx = (cz + dz) * width + (cx + dx);
                    heights[idx] = centerY;
                    water[idx] = false;
                    locked[idx] = true;
                }
            }
        }

        // 4. Smooth elevations radially outward ring-by-ring so slopes stay walkable (<= MAX_PARCEL_STEP).
        int maxRing = Math.max(cx, cz);
        for (int ring = 1; ring <= maxRing; ring++) {
            for (int gz = Math.max(0, cz - ring); gz <= Math.min(depth - 1, cz + ring); gz++) {
                for (int gx = Math.max(0, cx - ring); gx <= Math.min(width - 1, cx + ring); gx++) {
                    if (Math.max(Math.abs(gx - cx), Math.abs(gz - cz)) != ring) {
                        continue;
                    }
                    int idx = gz * width + gx;
                    if (locked[idx]) {
                        continue;
                    }
                    int inwardX = gx - Integer.signum(gx - cx);
                    int inwardZ = gz - Integer.signum(gz - cz);
                    int refY = heights[inwardZ * width + inwardX];
                    if (water[idx]) {
                        // Keep bridge deck at least 1 block above water surface and smooth to approach bank.
                        int minClearY = heights[idx] + 1;
                        int target = Math.max(minClearY, Math.min(refY, minClearY + 2));
                        heights[idx] = clamp(target, centerY - MAX_OFFSET_FROM_CENTER, centerY + MAX_OFFSET_FROM_CENTER);
                    } else {
                        int clampedToNeighbor = clamp(heights[idx], refY - MAX_PARCEL_STEP, refY + MAX_PARCEL_STEP);
                        heights[idx] = clamp(
                                clampedToNeighbor,
                                centerY - MAX_OFFSET_FROM_CENTER,
                                centerY + MAX_OFFSET_FROM_CENTER
                        );
                    }
                }
            }
        }

        List<Integer> heightList = new ArrayList<>(total);
        List<Boolean> waterList = new ArrayList<>(total);
        for (int i = 0; i < total; i++) {
            heightList.add(heights[i]);
            waterList.add(water[i]);
        }
        return new SampledTerrain(heightList, waterList, water);
    }

    /**
     * Probes natural surface Y at world column {@code (x, z)}, descending past tree trunks,
     * foliage, snow layers, and plants so trees never create floating buildings.
     *
     * @param level authoritative server level
     * @param x     world X
     * @param z     world Z
     * @return natural ground or water surface probe
     */
    public static ColumnProbe probeNaturalSurface(ServerLevel level, int x, int z) {
        if (!level.getChunkSource().hasChunk(
                SectionPos.blockToSectionCoord(x), SectionPos.blockToSectionCoord(z))) {
            return new ColumnProbe(level.getMinY(), false, false);
        }
        int startY = Math.min(
                level.getMaxY() - 1,
                level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z)
        );
        int minY = level.getMinY();
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        for (int y = startY; y >= minY; y--) {
            cursor.set(x, y, z);
            BlockState state = level.getBlockState(cursor);
            if (state.isAir()
                    || state.is(BlockTags.LEAVES)
                    || state.is(BlockTags.LOGS)
                    || state.is(BlockTags.FLOWERS)
                    || state.is(BlockTags.SAPLINGS)
                    || state.is(BlockTags.CROPS)) {
                continue;
            }
            if (!state.getFluidState().isEmpty()) {
                return new ColumnProbe(y, state.getFluidState().is(FluidTags.WATER) || true, true);
            }
            if (state.is(BlockTags.REPLACEABLE)) {
                continue;
            }
            return new ColumnProbe(y, false, true);
        }
        return new ColumnProbe(minY, false, false);
    }

    /**
     * Checks whether a starter site around {@code center} has solid ground at the center and
     * gentle enough terrain across its starter radius for founding an outpost.
     *
     * @param level  authoritative server level
     * @param center clicked block position
     * @param radius half-width of starter site in blocks
     * @return {@code true} if suitable for founding a terraced outpost
     */
    public static boolean isScenicFoundingSite(ServerLevel level, BlockPos center, int radius) {
        ColumnProbe centerProbe = probeNaturalSurface(level, center.getX(), center.getZ());
        if (!centerProbe.valid() || centerProbe.isWater()) {
            return false;
        }
        int baseY = centerProbe.surfaceY();
        int dryColumns = 0;
        int totalColumns = 0;
        for (int dx = -radius; dx <= radius; dx += 2) {
            for (int dz = -radius; dz <= radius; dz += 2) {
                ColumnProbe p = probeNaturalSurface(level, center.getX() + dx, center.getZ() + dz);
                if (!p.valid()) {
                    return false;
                }
                totalColumns++;
                if (!p.isWater()) {
                    if (Math.abs(p.surfaceY() - baseY) <= 6) {
                        dryColumns++;
                    }
                }
            }
        }
        // Require at least 60% buildable dry terrain so rivers/hillsides are welcomed, oceans rejected.
        return totalColumns > 0 && dryColumns * 10 >= totalColumns * 6;
    }

    private static int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }
}
