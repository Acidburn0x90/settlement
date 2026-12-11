package com.settlement.mc.adapter;

import com.settlement.mc.adapter.SettlementConstructionQueue.BlockWrite;
import com.settlement.sim.core.IntPos;
import com.settlement.sim.core.town.SettlementSite;
import com.settlement.sim.core.town.SettlementStage;
import com.settlement.sim.core.town.WfcTownGrid;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.SectionPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.BellBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CarpetBlock;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.FlowerBlock;
import net.minecraft.world.level.block.FlowerPotBlock;
import net.minecraft.world.level.block.LadderBlock;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.PressurePlateBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Applies terrain-conforming initial WFC placement, concentric delta evolution, stone retaining
 * terraces, bridges, outward approach roads, and clean dismantling on an authoritative
 * {@link ServerLevel} via two-pass placement (structural solids first, then support-dependent
 * fixtures and atomic door/bed pairs).
 */
public final class OutpostPlacer {

    /** Maximum depth of stone/dirt retaining plinths beneath hillside parcels. */
    private static final int MAX_FOUNDATION_DROP = 10;

    private OutpostPlacer() {
    }

    /**
     * Places a newly founded terrain-conforming settlement site.
     *
     * @param level    authoritative server level
     * @param site     founded site
     * @param allSites all chartered sites (for inter-town road connections)
     * @return number of block writes applied immediately
     */
    public static int placeInitial(
            ServerLevel level, SettlementSite site, Collection<SettlementSite> allSites) {
        if (level == null || site == null) {
            throw new IllegalArgumentException("level and site must not be null");
        }
        List<BlockWrite> writes = new ArrayList<>();
        appendParcelClearAndFoundations(level, site, null, writes);

        Map<IntPos, BlockState> target = new LinkedHashMap<>(ModuleVoxelPalette.projectSite(site));
        target.putAll(OutwardRoadPlanner.planRoadsAndBridges(level, site, allSites));
        appendTwoPassPlacements(target, null, writes);

        return SettlementConstructionQueue.submit(level, site.settlementId(), writes);
    }

    /**
     * Backward-compatible overload placing a site without inter-town road links.
     */
    public static int placeInitial(ServerLevel level, SettlementSite site) {
        return placeInitial(level, site, List.of());
    }

    /**
     * Applies a concentric WFC evolution delta between {@code previous} and {@code upgraded}:
     * clears newly claimed outer parcels, builds hillside retaining terraces, removes obsolete
     * blocks top-down, and places upgraded structures, bridges, and outward roads in two passes.
     *
     * @param level    authoritative server level
     * @param previous previous settlement site
     * @param upgraded evolved settlement site
     * @param allSites all chartered sites (for inter-town road links)
     * @return number of block writes applied immediately
     */
    public static int applyEvolution(
            ServerLevel level,
            SettlementSite previous,
            SettlementSite upgraded,
            Collection<SettlementSite> allSites
    ) {
        if (level == null || previous == null || upgraded == null) {
            throw new IllegalArgumentException("level, previous, and upgraded must not be null");
        }
        Map<IntPos, BlockState> prevMap = ModuleVoxelPalette.projectSite(previous);
        Map<IntPos, BlockState> nextMap = new LinkedHashMap<>(ModuleVoxelPalette.projectSite(upgraded));
        Map<IntPos, BlockState> roads = OutwardRoadPlanner.planRoadsAndBridges(level, upgraded, allSites);
        // Let structures win inside the WFC parcel grid; outward roads populate outside.
        for (Map.Entry<IntPos, BlockState> entry : roads.entrySet()) {
            nextMap.putIfAbsent(entry.getKey(), entry.getValue());
        }

        List<BlockWrite> writes = new ArrayList<>();

        // 1. Clear surface clutter & ground retaining terraces on any newly expanded outer parcels.
        appendParcelClearAndFoundations(level, upgraded, previous, writes);

        // 2. Remove obsolete blocks top-down so old fixtures never drop items.
        List<IntPos> removals = new ArrayList<>();
        for (IntPos pos : prevMap.keySet()) {
            if (!nextMap.containsKey(pos)) {
                removals.add(pos);
            }
        }
        removals.sort(Comparator.comparingInt(IntPos::y).reversed());
        BlockState air = Blocks.AIR.defaultBlockState();
        for (int i = 0, n = removals.size(); i < n; i++) {
            writes.add(new BlockWrite(removals.get(i), air, 3));
        }

        // 3. Place changed/new structural blocks bottom-up, then support-dependent fixtures.
        appendTwoPassPlacements(nextMap, prevMap, writes);

        return SettlementConstructionQueue.submit(level, upgraded.settlementId(), writes);
    }

    /**
     * Backward-compatible overload evolving a site without inter-town road links.
     */
    public static int applyEvolution(ServerLevel level, SettlementSite previous, SettlementSite upgraded) {
        return applyEvolution(level, previous, upgraded, List.of());
    }

    /**
     * Cleanly dismantles a chartered settlement site, cancelling any active construction queue,
     * clearing structures top-down, and restoring dry parcel surfaces back to grass.
     *
     * @param level authoritative server level
     * @param site  site to dismantle
     * @return number of blocks restored or cleared
     */
    public static int dismantle(ServerLevel level, SettlementSite site) {
        if (level == null || site == null) {
            throw new IllegalArgumentException("level and site must not be null");
        }
        SettlementConstructionQueue.cancel(level, site.settlementId());
        Map<IntPos, BlockState> blueprint = ModuleVoxelPalette.projectSite(site);
        List<IntPos> positions = new ArrayList<>(blueprint.keySet());
        positions.sort(Comparator.comparingInt(IntPos::y).reversed());

        WfcTownGrid grid = site.grid();
        int originX = site.centerX() - grid.footprintBlocksWidth() / 2;
        int originZ = site.centerZ() - grid.footprintBlocksDepth() / 2;

        int changed = 0;
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        BlockState grass = Blocks.GRASS_BLOCK.defaultBlockState();
        BlockState air = Blocks.AIR.defaultBlockState();

        for (int i = 0, n = positions.size(); i < n; i++) {
            IntPos pos = positions.get(i);
            cursor.set(pos.x(), pos.y(), pos.z());
            if (!level.isInWorldBounds(cursor) || !isLoaded(level, pos.x(), pos.z())) {
                continue;
            }
            BlockState existing = level.getBlockState(cursor);
            if (existing.getDestroySpeed(level, cursor) < 0.0F) {
                continue;
            }
            int gx = Math.floorDiv(pos.x() - originX, WfcTownGrid.MODULE_SIZE);
            int gz = Math.floorDiv(pos.z() - originZ, WfcTownGrid.MODULE_SIZE);
            boolean inBounds = gx >= 0 && gx < grid.width() && gz >= 0 && gz < grid.depth();
            boolean isDryFloor = inBounds
                    && !site.isWaterCell(gx, gz)
                    && pos.y() == site.cellY(gx, gz);
            BlockState replacement = isDryFloor ? grass : air;
            if (!existing.equals(replacement) && level.setBlock(cursor, replacement, 3)) {
                changed++;
            }
        }
        return changed;
    }

    private static void appendParcelClearAndFoundations(
            ServerLevel level,
            SettlementSite site,
            SettlementSite previous,
            List<BlockWrite> writes
    ) {
        WfcTownGrid grid = site.grid();
        int originX = site.centerX() - grid.footprintBlocksWidth() / 2;
        int originZ = site.centerZ() - grid.footprintBlocksDepth() / 2;
        BlockState air = Blocks.AIR.defaultBlockState();
        BlockState plinthBlock = site.grid().stage().ordinal() >= SettlementStage.TOWN.ordinal()
                ? Blocks.STONE_BRICKS.defaultBlockState()
                : Blocks.COBBLESTONE.defaultBlockState();
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();

        for (int gz = 0; gz < grid.depth(); gz++) {
            for (int gx = 0; gx < grid.width(); gx++) {
                int cellOriginX = originX + gx * WfcTownGrid.MODULE_SIZE;
                int cellOriginZ = originZ + gz * WfcTownGrid.MODULE_SIZE;
                // Skip clearing already-cleared inner parcels on evolution (obsolete delta clears them)
                boolean alreadyCovered = previous != null
                        && previous.containsHorizontal(cellOriginX + 2, cellOriginZ + 2);
                int cellY = site.cellY(gx, gz);
                boolean isWater = site.isWaterCell(gx, gz);

                if (!alreadyCovered) {
                    int topClear = Math.min(level.getMaxY() - 1, cellY + ModuleVoxelPalette.MAX_MODULE_HEIGHT);
                    for (int y = topClear; y >= cellY + 1; y--) {
                        for (int lx = 0; lx < WfcTownGrid.MODULE_SIZE; lx++) {
                            for (int lz = 0; lz < WfcTownGrid.MODULE_SIZE; lz++) {
                                int wx = cellOriginX + lx;
                                int wz = cellOriginZ + lz;
                                if (!isLoaded(level, wx, wz)) {
                                    continue;
                                }
                                cursor.set(wx, y, wz);
                                BlockState existing = level.getBlockState(cursor);
                                if (!existing.isAir() && existing.getDestroySpeed(level, cursor) >= 0.0F) {
                                    writes.add(new BlockWrite(new IntPos(wx, y, wz), air, 3));
                                }
                            }
                        }
                    }
                }

                // Ground retaining terraces beneath dry parcels so hillside towns sit on solid stone plinths!
                if (!isWater) {
                    for (int lx = 0; lx < WfcTownGrid.MODULE_SIZE; lx++) {
                        for (int lz = 0; lz < WfcTownGrid.MODULE_SIZE; lz++) {
                            int wx = cellOriginX + lx;
                            int wz = cellOriginZ + lz;
                            if (!isLoaded(level, wx, wz)) {
                                continue;
                            }
                            boolean rim = lx == 0 || lx == 4 || lz == 0 || lz == 4;
                            BlockState fill = rim ? plinthBlock : Blocks.DIRT.defaultBlockState();
                            for (int drop = 1; drop <= MAX_FOUNDATION_DROP; drop++) {
                                int wy = cellY - drop;
                                if (wy < level.getMinY()) {
                                    break;
                                }
                                cursor.set(wx, wy, wz);
                                BlockState below = level.getBlockState(cursor);
                                if (!below.isAir() && below.getFluidState().isEmpty()) {
                                    break;
                                }
                                writes.add(new BlockWrite(new IntPos(wx, wy, wz), fill, 3));
                            }
                        }
                    }
                }
            }
        }
    }

    private static void appendTwoPassPlacements(
            Map<IntPos, BlockState> nextMap,
            Map<IntPos, BlockState> prevMap,
            List<BlockWrite> writes
    ) {
        List<Map.Entry<IntPos, BlockState>> solids = new ArrayList<>();
        List<Map.Entry<IntPos, BlockState>> fixtures = new ArrayList<>();
        List<Map.Entry<IntPos, BlockState>> doorsLower = new ArrayList<>();
        List<Map.Entry<IntPos, BlockState>> bedsFoot = new ArrayList<>();

        for (Map.Entry<IntPos, BlockState> entry : nextMap.entrySet()) {
            BlockState target = entry.getValue();
            if (prevMap != null && target.equals(prevMap.get(entry.getKey()))) {
                continue;
            }
            Block block = target.getBlock();
            if (block instanceof DoorBlock) {
                if (target.getValue(DoorBlock.HALF) == DoubleBlockHalf.LOWER) {
                    doorsLower.add(entry);
                }
                // Upper half is paired right after lower half below
                continue;
            }
            if (block instanceof BedBlock) {
                if (target.getValue(BedBlock.PART) == BedPart.FOOT) {
                    bedsFoot.add(entry);
                }
                // Head half is paired right after foot half below
                continue;
            }
            if (isFixtureBlock(block)) {
                fixtures.add(entry);
            } else {
                solids.add(entry);
            }
        }

        // Pass 1: Structural solid blocks bottom-up (walls, floors, roofs, gables, stairs, piers, bridges)
        solids.sort(Comparator.comparingInt(e -> e.getKey().y()));
        for (int i = 0, n = solids.size(); i < n; i++) {
            Map.Entry<IntPos, BlockState> e = solids.get(i);
            writes.add(new BlockWrite(e.getKey(), e.getValue(), 3));
        }

        // Pass 2A: Support-dependent fixtures (lanterns, bells, crops, carpets, ladders, flowers)
        fixtures.sort(Comparator.comparingInt(e -> e.getKey().y()));
        for (int i = 0, n = fixtures.size(); i < n; i++) {
            Map.Entry<IntPos, BlockState> e = fixtures.get(i);
            writes.add(new BlockWrite(e.getKey(), e.getValue(), 3));
        }

        // Pass 2B: Atomic two-part doors (lower flag 2 -> upper flag 3)
        for (int i = 0, n = doorsLower.size(); i < n; i++) {
            Map.Entry<IntPos, BlockState> e = doorsLower.get(i);
            IntPos lowerPos = e.getKey();
            BlockState lowerState = e.getValue();
            IntPos upperPos = new IntPos(lowerPos.x(), lowerPos.y() + 1, lowerPos.z());
            BlockState upperState = nextMap.getOrDefault(
                    upperPos, lowerState.setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER));
            writes.add(new BlockWrite(lowerPos, lowerState, 2));
            writes.add(new BlockWrite(upperPos, upperState, 3));
        }

        // Pass 2C: Atomic two-part beds (foot flag 2 -> head flag 3)
        for (int i = 0, n = bedsFoot.size(); i < n; i++) {
            Map.Entry<IntPos, BlockState> e = bedsFoot.get(i);
            IntPos footPos = e.getKey();
            BlockState footState = e.getValue();
            Direction facing = footState.getValue(BedBlock.FACING);
            IntPos headPos = new IntPos(
                    footPos.x() + facing.getStepX(), footPos.y(), footPos.z() + facing.getStepZ());
            BlockState headState = nextMap.getOrDefault(
                    headPos, footState.setValue(BedBlock.PART, BedPart.HEAD));
            writes.add(new BlockWrite(footPos, footState, 2));
            writes.add(new BlockWrite(headPos, headState, 3));
        }
    }

    private static boolean isFixtureBlock(Block block) {
        return block instanceof LanternBlock
                || block instanceof BellBlock
                || block instanceof CropBlock
                || block instanceof CarpetBlock
                || block instanceof LadderBlock
                || block instanceof FlowerBlock
                || block instanceof FlowerPotBlock
                || block instanceof PressurePlateBlock;
    }

    private static boolean isLoaded(ServerLevel level, int x, int z) {
        return level.getChunkSource().hasChunk(
                SectionPos.blockToSectionCoord(x), SectionPos.blockToSectionCoord(z));
    }
}
