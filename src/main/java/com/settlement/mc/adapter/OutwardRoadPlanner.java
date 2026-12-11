package com.settlement.mc.adapter;

import com.settlement.sim.core.IntPos;
import com.settlement.sim.core.town.SettlementSite;
import com.settlement.sim.core.town.SettlementStage;
import com.settlement.sim.core.town.WfcTownGrid;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.state.BlockState;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Projects organic terrain-following approach roads and inter-settlement highways with
 * automatic timber/stone bridges over rivers and ravines.
 */
public final class OutwardRoadPlanner {

    /** Maximum distance between two settlements for an automatic connecting highway. */
    public static final int MAX_INTER_TOWN_ROAD_DISTANCE = 180;

    private OutwardRoadPlanner() {
    }

    /**
     * Plans outward cardinal approach roads extending beyond the WFC grid perimeter and
     * connecting roads to nearby chartered settlements, automatically bridging water and gullies.
     *
     * @param level    authoritative server level
     * @param site     target settlement site
     * @param allSites all chartered sites in the world (for inter-town highway links)
     * @return map of world positions to block states (including air clearance above road decks)
     */
    public static Map<IntPos, BlockState> planRoadsAndBridges(
            ServerLevel level, SettlementSite site, Collection<SettlementSite> allSites) {
        Map<IntPos, BlockState> out = new LinkedHashMap<>();
        SettlementStage stage = site.grid().stage();
        if (stage == SettlementStage.HAMLET) {
            return out;
        }
        int reach = switch (stage) {
            case VILLAGE -> 16;
            case TOWN -> 24;
            case CITY -> 32;
            case REGION -> 40;
            default -> 0;
        };

        WfcTownGrid grid = site.grid();
        int halfW = grid.footprintBlocksWidth() / 2;
        int halfD = grid.footprintBlocksDepth() / 2;
        int cx = site.centerX();
        int cz = site.centerZ();

        // Cardinal gate positions right at the outer border of the WFC grid
        traceRoadRay(level, out, stage, cx, site.cellY(grid.centerX(), 0), cz - halfD, 0, -1, reach);
        traceRoadRay(level, out, stage, cx, site.cellY(grid.centerX(), grid.depth() - 1), cz + halfD, 0, 1, reach);
        traceRoadRay(level, out, stage, cx - halfW, site.cellY(0, grid.centerZ()), cz, -1, 0, reach);
        traceRoadRay(level, out, stage, cx + halfW, site.cellY(grid.width() - 1, grid.centerZ()), cz, 1, 0, reach);

        // Inter-settlement roads with bridges connecting neighboring towns
        if (allSites != null) {
            for (SettlementSite other : allSites) {
                if (other.settlementId().equals(site.settlementId())) {
                    continue;
                }
                long distSq = site.horizontalDistanceSquared(other.centerX(), other.centerZ());
                if (distSq <= (long) MAX_INTER_TOWN_ROAD_DISTANCE * MAX_INTER_TOWN_ROAD_DISTANCE) {
                    traceHighwayBetween(level, out, stage, site, other);
                }
            }
        }
        return out;
    }

    private static void traceRoadRay(
            ServerLevel level,
            Map<IntPos, BlockState> out,
            SettlementStage stage,
            int startX,
            int startY,
            int startZ,
            int stepX,
            int stepZ,
            int length
    ) {
        int currentY = startY;
        boolean eastWest = stepX != 0;
        for (int i = 1; i <= length; i++) {
            int x = startX + stepX * i;
            int z = startZ + stepZ * i;
            currentY = paintRoadSlice(level, out, stage, x, z, currentY, eastWest, i % 8 == 0);
        }
    }

    private static void traceHighwayBetween(
            ServerLevel level,
            Map<IntPos, BlockState> out,
            SettlementStage stage,
            SettlementSite from,
            SettlementSite to
    ) {
        int x = from.centerX();
        int z = from.centerZ();
        int tx = to.centerX();
        int tz = to.centerZ();
        int currentY = from.centerY();
        int steps = 0;
        int maxSteps = MAX_INTER_TOWN_ROAD_DISTANCE * 2;

        while ((x != tx || z != tz) && steps < maxSteps) {
            int dx = tx - x;
            int dz = tz - z;
            boolean moveX = Math.abs(dx) >= Math.abs(dz);
            if (moveX) {
                x += Integer.signum(dx);
            } else {
                z += Integer.signum(dz);
            }
            steps++;
            // Skip columns inside either settlement's own WFC parcel footprint
            if (from.containsHorizontal(x, z) || to.containsHorizontal(x, z)) {
                TerrainHeightPlanner.ColumnProbe probe = TerrainHeightPlanner.probeNaturalSurface(level, x, z);
                if (probe.valid() && !probe.isWater()) {
                    currentY = probe.surfaceY();
                }
                continue;
            }
            currentY = paintRoadSlice(level, out, stage, x, z, currentY, moveX, steps % 10 == 0);
        }
    }

    private static int paintRoadSlice(
            ServerLevel level,
            Map<IntPos, BlockState> out,
            SettlementStage stage,
            int x,
            int z,
            int prevY,
            boolean eastWest,
            boolean placeLamp
    ) {
        TerrainHeightPlanner.ColumnProbe centerProbe = TerrainHeightPlanner.probeNaturalSurface(level, x, z);
        if (!centerProbe.valid()) {
            return prevY;
        }
        boolean stoneTier = stage.ordinal() >= SettlementStage.TOWN.ordinal();
        boolean bridgeNeeded = centerProbe.isWater() || (prevY - centerProbe.surfaceY() >= 3);

        int deckY;
        if (bridgeNeeded) {
            // Keep bridge deck smoothly above water or ravine without dropping
            deckY = centerProbe.isWater() ? Math.max(prevY, centerProbe.surfaceY() + 1) : prevY;
        } else {
            // Conform smoothly to natural hills (at most +/-1 block per horizontal step)
            int diff = centerProbe.surfaceY() - prevY;
            deckY = prevY + Math.max(-1, Math.min(1, diff));
        }

        BlockState mainDeck = switch (stage) {
            case HAMLET, VILLAGE -> bridgeNeeded
                    ? Blocks.OAK_PLANKS.defaultBlockState()
                    : Blocks.DIRT_PATH.defaultBlockState();
            case TOWN -> bridgeNeeded
                    ? Blocks.STONE_BRICKS.defaultBlockState()
                    : Blocks.COBBLESTONE.defaultBlockState();
            case CITY, REGION -> bridgeNeeded
                    ? Blocks.STONE_BRICKS.defaultBlockState()
                    : Blocks.POLISHED_ANDESITE.defaultBlockState();
        };
        BlockState edgeBlock = stoneTier
                ? Blocks.STONE_BRICKS.defaultBlockState()
                : (bridgeNeeded ? Blocks.OAK_LOG.defaultBlockState() : Blocks.GRAVEL.defaultBlockState());
        BlockState railBlock = stoneTier
                ? Blocks.STONE_BRICK_WALL.defaultBlockState()
                : Blocks.OAK_FENCE.defaultBlockState();

        for (int side = -1; side <= 1; side++) {
            int bx = eastWest ? x : x + side;
            int bz = eastWest ? z + side : z;
            BlockState surface = (side == 0) ? mainDeck : edgeBlock;
            out.put(new IntPos(bx, deckY, bz), surface);
            // Clear 3 blocks of walkable headroom above the road/bridge
            for (int hy = 1; hy <= 3; hy++) {
                out.put(new IntPos(bx, deckY + hy, bz), Blocks.AIR.defaultBlockState());
            }
            if (bridgeNeeded && side != 0) {
                // Bridge railings on both sides
                out.put(new IntPos(bx, deckY + 1, bz), railBlock);
                // Support piers every 4 blocks reaching down to riverbed/gully floor
                if (Math.floorMod(eastWest ? x : z, 4) == 0) {
                    int pierBottom = Math.max(level.getMinY() + 1, centerProbe.surfaceY() - 6);
                    BlockState pier = stoneTier
                            ? Blocks.STONE_BRICKS.defaultBlockState()
                            : Blocks.OAK_LOG.defaultBlockState();
                    for (int py = deckY - 1; py >= pierBottom; py--) {
                        out.put(new IntPos(bx, py, bz), pier);
                    }
                }
            } else if (!bridgeNeeded) {
                // Ground road embankment up to 2 blocks down on hillside cuts
                for (int dy = 1; dy <= 2; dy++) {
                    TerrainHeightPlanner.ColumnProbe sp = TerrainHeightPlanner.probeNaturalSurface(level, bx, bz);
                    if (sp.valid() && sp.surfaceY() < deckY - dy + 1) {
                        out.put(new IntPos(bx, deckY - dy, bz),
                                stoneTier ? Blocks.COBBLESTONE.defaultBlockState() : Blocks.DIRT.defaultBlockState());
                    }
                }
            }
        }

        if (placeLamp) {
            int lx = eastWest ? x : x + 2;
            int lz = eastWest ? z + 2 : z;
            if (bridgeNeeded) {
                int rlx = eastWest ? x : x + 1;
                int rlz = eastWest ? z + 1 : z;
                out.put(new IntPos(rlx, deckY + 2, rlz),
                        Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, false));
            } else {
                out.put(new IntPos(lx, deckY, lz), edgeBlock);
                out.put(new IntPos(lx, deckY + 1, lz), railBlock);
                out.put(new IntPos(lx, deckY + 2, lz), railBlock);
                out.put(new IntPos(lx, deckY + 3, lz),
                        Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, false));
            }
        }
        return deckY;
    }
}
