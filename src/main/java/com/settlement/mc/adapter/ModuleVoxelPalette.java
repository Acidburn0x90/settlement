package com.settlement.mc.adapter;

import com.settlement.sim.core.IntPos;
import com.settlement.sim.core.town.SettlementSite;
import com.settlement.sim.core.town.WfcModule;
import com.settlement.sim.core.town.WfcTownGrid;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.BellBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.LadderBlock;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.block.state.properties.BellAttachType;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.SlabType;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Projects terrain-aware {@link SettlementSite} and {@link WfcTownGrid} modules into concrete
 * Minecraft 26.1 {@link BlockState} blueprints.
 * <p>
 * Design invariants:
 * <ul>
 *   <li>Zero {@code BARREL} blocks anywhere (prevents accidental Fisherman job grabs).</li>
 *   <li>Every hanging lantern, bell, door, bed, crop, and carpet has a valid structural support.</li>
 *   <li>Every pitched roof has closed solid gable end-walls.</li>
 *   <li>Water basins ({@code WELL_PLAZA}, {@code CIVIC_FOUNTAIN}) are 100% enclosed by stone rims.</li>
 *   <li>Perimeter walls align to N/S/E/W grid boundaries with corner bastion towers.</li>
 *   <li>Cities unite {@code CATHEDRAL_NAVE} + 8 {@code CATHEDRAL_WING} parcels into one 15x15 Gothic Cathedral.</li>
 * </ul>
 */
public final class ModuleVoxelPalette {

    /** Maximum relative height above a parcel's ground Y used by any module (cathedral spire). */
    public static final int MAX_MODULE_HEIGHT = 22;

    private ModuleVoxelPalette() {
    }

    /**
     * Projects an entire terrain-aware {@link SettlementSite}, honoring per-parcel elevations,
     * road elevation stairs, retaining terraces, bridges, and border-aligned walls.
     *
     * @param site settlement site with grid and per-parcel heights
     * @return ordered map of world positions to target {@link BlockState}s
     */
    public static Map<IntPos, BlockState> projectSite(SettlementSite site) {
        if (site == null) {
            throw new IllegalArgumentException("site must not be null");
        }
        WfcTownGrid grid = site.grid();
        Map<IntPos, BlockState> blueprint = new LinkedHashMap<>();
        int originX = site.centerX() - grid.footprintBlocksWidth() / 2;
        int originZ = site.centerZ() - grid.footprintBlocksDepth() / 2;

        for (int gz = 0; gz < grid.depth(); gz++) {
            for (int gx = 0; gx < grid.width(); gx++) {
                WfcModule module = grid.moduleAt(gx, gz);
                int cellOriginX = originX + gx * WfcTownGrid.MODULE_SIZE;
                int cellOriginZ = originZ + gz * WfcTownGrid.MODULE_SIZE;
                int cellY = site.cellY(gx, gz);
                paintModule(blueprint, site, grid, gx, gz, module, cellOriginX, cellY, cellOriginZ);
            }
        }
        return blueprint;
    }

    /**
     * Backward-compatible flat projection helper centering {@code grid} at {@code (centerX, baseY, centerZ)}.
     *
     * @param grid    solved modular town layout
     * @param centerX center world X
     * @param baseY   ground surface Y
     * @param centerZ center world Z
     * @return ordered map of world positions to target {@link BlockState}s
     */
    public static Map<IntPos, BlockState> projectGrid(WfcTownGrid grid, int centerX, int baseY, int centerZ) {
        if (grid == null) {
            throw new IllegalArgumentException("grid must not be null");
        }
        SettlementSite flat = new SettlementSite(java.util.UUID.nameUUIDFromBytes("flat".getBytes()), centerX, baseY, centerZ, grid);
        return projectSite(flat);
    }

    private static void paintModule(
            Map<IntPos, BlockState> out,
            SettlementSite site,
            WfcTownGrid grid,
            int gx,
            int gz,
            WfcModule module,
            int ox,
            int by,
            int oz
    ) {
        int variant = Math.floorMod(gx * 31 + gz * 17, 4);
        switch (module) {
            case CAMPFIRE_PLAZA -> paintCampfirePlaza(out, ox, by, oz);
            case WOOL_TENT -> paintWoolTent(out, ox, by, oz, variant);
            case SUPPLY_CACHE -> paintSupplyCache(out, ox, by, oz);
            case OUTPOST_PATH -> paintRoad(out, site, grid, gx, gz, ox, by, oz,
                    Blocks.DIRT_PATH.defaultBlockState(), Blocks.GRAVEL.defaultBlockState(),
                    Blocks.COBBLESTONE_STAIRS, false, false);
            case PALISADE_WATCH -> paintPalisadeWatch(out, grid, gx, gz, ox, by, oz);
            case OPEN_CLEAR -> paintOpenClear(out, ox, by, oz, variant);
            case WELL_PLAZA -> paintWellPlaza(out, ox, by, oz);
            case TIMBER_COTTAGE -> paintTimberCottage(out, ox, by, oz, false, variant);
            case GRANARY_BARN -> paintGranaryBarn(out, ox, by, oz);
            case FARM_PLOT -> paintFarmPlot(out, ox, by, oz, variant);
            case VILLAGE_ROAD -> paintRoad(out, site, grid, gx, gz, ox, by, oz,
                    Blocks.DIRT_PATH.defaultBlockState(), Blocks.GRAVEL.defaultBlockState(),
                    Blocks.COBBLESTONE_STAIRS, true, false);
            case MARKET_SQUARE -> paintMarketSquare(out, ox, by, oz);
            case TOWNHOUSE_2F -> paintTimberCottage(out, ox, by, oz, true, variant);
            case SMITHY_WORKSHOP -> paintSmithyWorkshop(out, ox, by, oz);
            case BAKERY_TAVERN -> paintBakeryTavern(out, ox, by, oz);
            case GUILDHALL -> paintGuildhall(out, ox, by, oz);
            case TOWN_ROAD -> paintRoad(out, site, grid, gx, gz, ox, by, oz,
                    Blocks.COBBLESTONE.defaultBlockState(), Blocks.STONE_BRICKS.defaultBlockState(),
                    Blocks.COBBLESTONE_STAIRS, true, false);
            case CATHEDRAL_NAVE -> paintCathedralNave(out, ox, by, oz);
            case CATHEDRAL_WING -> paintCathedralWing(out, grid, gx, gz, ox, by, oz);
            case STONE_MANOR -> paintStoneManor(out, ox, by, oz, variant);
            case CIVIC_FOUNTAIN -> paintCivicFountain(out, ox, by, oz);
            case CITADEL_WALL -> paintCitadelWall(out, grid, gx, gz, ox, by, oz);
            case GRAND_AVENUE -> paintRoad(out, site, grid, gx, gz, ox, by, oz,
                    Blocks.CHISELED_STONE_BRICKS.defaultBlockState(), Blocks.POLISHED_ANDESITE.defaultBlockState(),
                    Blocks.STONE_BRICK_STAIRS, true, true);
            case BRIDGE_TIMBER -> paintBridge(out, grid, gx, gz, ox, by, oz, false);
            case BRIDGE_STONE -> paintBridge(out, grid, gx, gz, ox, by, oz, true);
            case RIVERSIDE_DOCK -> paintRiversideDock(out, ox, by, oz);
        }
    }

    private static void put(Map<IntPos, BlockState> out, int ox, int by, int oz, int lx, int ly, int lz, BlockState state) {
        out.put(new IntPos(ox + lx, by + ly, oz + lz), state);
    }

    private static void fillFloor(Map<IntPos, BlockState> out, int ox, int by, int oz, BlockState state) {
        for (int lx = 0; lx < 5; lx++) {
            for (int lz = 0; lz < 5; lz++) {
                put(out, ox, by, oz, lx, 0, lz, state);
            }
        }
    }

    /** Places a properly paired two-half bed (foot at (fx,y,fz), head offset by {@code facing}). */
    private static void putBed(
            Map<IntPos, BlockState> out, int ox, int by, int oz, int fx, int y, int fz, Direction facing, Block bedBlock) {
        BlockState foot = bedBlock.defaultBlockState()
                .setValue(BedBlock.FACING, facing)
                .setValue(BedBlock.PART, BedPart.FOOT);
        BlockState head = bedBlock.defaultBlockState()
                .setValue(BedBlock.FACING, facing)
                .setValue(BedBlock.PART, BedPart.HEAD);
        put(out, ox, by, oz, fx, y, fz, foot);
        put(out, ox, by, oz, fx + facing.getStepX(), y, fz + facing.getStepZ(), head);
    }

    /** Places a properly paired two-half wooden door at (lx, y..y+1, lz). */
    private static void putDoor(
            Map<IntPos, BlockState> out, int ox, int by, int oz, int lx, int y, int lz, Direction facing, Block doorBlock) {
        put(out, ox, by, oz, lx, y, lz, doorBlock.defaultBlockState()
                .setValue(DoorBlock.FACING, facing)
                .setValue(DoorBlock.HALF, DoubleBlockHalf.LOWER));
        put(out, ox, by, oz, lx, y + 1, lz, doorBlock.defaultBlockState()
                .setValue(DoorBlock.FACING, facing)
                .setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER));
    }

    private static void paintOpenClear(Map<IntPos, BlockState> out, int ox, int by, int oz, int variant) {
        fillFloor(out, ox, by, oz, Blocks.GRASS_BLOCK.defaultBlockState());
        BlockState flower = switch (variant) {
            case 0 -> Blocks.POPPY.defaultBlockState();
            case 1 -> Blocks.DANDELION.defaultBlockState();
            default -> Blocks.CORNFLOWER.defaultBlockState();
        };
        put(out, ox, by, oz, 1, 1, 1, flower);
        put(out, ox, by, oz, 3, 1, 3, Blocks.DANDELION.defaultBlockState());
    }

    private static void paintCampfirePlaza(Map<IntPos, BlockState> out, int ox, int by, int oz) {
        fillFloor(out, ox, by, oz, Blocks.DIRT_PATH.defaultBlockState());
        for (int lx = 1; lx <= 3; lx++) {
            for (int lz = 1; lz <= 3; lz++) {
                put(out, ox, by, oz, lx, 0, lz, Blocks.GRAVEL.defaultBlockState());
            }
        }
        put(out, ox, by, oz, 2, 0, 2, Blocks.COBBLESTONE.defaultBlockState());
        put(out, ox, by, oz, 2, 1, 2, Blocks.CAMPFIRE.defaultBlockState().setValue(CampfireBlock.LIT, true));
        // Log benches facing the campfire
        put(out, ox, by, oz, 0, 1, 2, Blocks.OAK_STAIRS.defaultBlockState().setValue(StairBlock.FACING, Direction.WEST));
        put(out, ox, by, oz, 4, 1, 2, Blocks.OAK_STAIRS.defaultBlockState().setValue(StairBlock.FACING, Direction.EAST));
        put(out, ox, by, oz, 2, 1, 0, Blocks.OAK_STAIRS.defaultBlockState().setValue(StairBlock.FACING, Direction.NORTH));
        // Sturdy lantern post
        put(out, ox, by, oz, 0, 1, 0, Blocks.OAK_FENCE.defaultBlockState());
        put(out, ox, by, oz, 0, 2, 0, Blocks.OAK_FENCE.defaultBlockState());
        put(out, ox, by, oz, 0, 3, 0, Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, false));
        put(out, ox, by, oz, 4, 1, 4, Blocks.HAY_BLOCK.defaultBlockState());
        put(out, ox, by, oz, 4, 0, 0, Blocks.COBBLESTONE.defaultBlockState());
        put(out, ox, by, oz, 4, 1, 0, Blocks.BELL.defaultBlockState().setValue(BellBlock.ATTACHMENT, BellAttachType.FLOOR));
    }

    private static void paintWoolTent(Map<IntPos, BlockState> out, int ox, int by, int oz, int variant) {
        fillFloor(out, ox, by, oz, Blocks.GRASS_BLOCK.defaultBlockState());
        // Interior floor planks so carpet/bed sit warmly inside
        for (int lx = 1; lx <= 3; lx++) {
            for (int lz = 1; lz <= 3; lz++) {
                put(out, ox, by, oz, lx, 0, lz, Blocks.OAK_PLANKS.defaultBlockState());
            }
        }
        BlockState accentWool = switch (variant) {
            case 0 -> Blocks.LIGHT_BLUE_WOOL.defaultBlockState();
            case 1 -> Blocks.RED_WOOL.defaultBlockState();
            case 2 -> Blocks.YELLOW_WOOL.defaultBlockState();
            default -> Blocks.GREEN_WOOL.defaultBlockState();
        };
        // Corner fence posts at y=1 supporting tent eaves at y=2
        put(out, ox, by, oz, 0, 1, 0, Blocks.OAK_FENCE.defaultBlockState());
        put(out, ox, by, oz, 4, 1, 0, Blocks.OAK_FENCE.defaultBlockState());
        put(out, ox, by, oz, 0, 1, 4, Blocks.OAK_FENCE.defaultBlockState());
        put(out, ox, by, oz, 4, 1, 4, Blocks.OAK_FENCE.defaultBlockState());
        // Side tent canvas walls (y=1..2) and pitched canopy (y=2..4)
        for (int lz = 0; lz < 5; lz++) {
            BlockState stripe = (lz % 2 == 0) ? Blocks.WHITE_WOOL.defaultBlockState() : accentWool;
            if (lz >= 1 && lz <= 3) {
                put(out, ox, by, oz, 0, 1, lz, stripe);
                put(out, ox, by, oz, 4, 1, lz, stripe);
            }
            put(out, ox, by, oz, 0, 2, lz, stripe);
            put(out, ox, by, oz, 4, 2, lz, stripe);
            put(out, ox, by, oz, 1, 3, lz, stripe);
            put(out, ox, by, oz, 3, 3, lz, stripe);
            put(out, ox, by, oz, 2, 4, lz, Blocks.WHITE_WOOL.defaultBlockState());
        }
        // Closed rear tent flap at lz=4 (y=1..3) so tents look solid from behind
        for (int lx = 1; lx <= 3; lx++) {
            put(out, ox, by, oz, lx, 1, 4, Blocks.WHITE_WOOL.defaultBlockState());
            put(out, ox, by, oz, lx, 2, 4, accentWool);
        }
        put(out, ox, by, oz, 2, 3, 4, Blocks.WHITE_WOOL.defaultBlockState());
        // Interior bed (villager HOME POI!), crafting table, pot (zero BARREL!), supported hanging lantern
        putBed(out, ox, by, oz, 1, 1, 2, Direction.SOUTH, variant % 2 == 0 ? Blocks.RED_BED : Blocks.WHITE_BED);
        put(out, ox, by, oz, 3, 1, 3, Blocks.CRAFTING_TABLE.defaultBlockState());
        put(out, ox, by, oz, 3, 1, 2, Blocks.DECORATED_POT.defaultBlockState());
        // Hangs directly below solid (2, 4, 2) WHITE_WOOL
        put(out, ox, by, oz, 2, 3, 2, Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true));
    }

    private static void paintSupplyCache(Map<IntPos, BlockState> out, int ox, int by, int oz) {
        fillFloor(out, ox, by, oz, Blocks.GRAVEL.defaultBlockState());
        for (int y = 1; y <= 2; y++) {
            put(out, ox, by, oz, 0, y, 0, Blocks.OAK_FENCE.defaultBlockState());
            put(out, ox, by, oz, 4, y, 0, Blocks.OAK_FENCE.defaultBlockState());
            put(out, ox, by, oz, 0, y, 4, Blocks.OAK_FENCE.defaultBlockState());
            put(out, ox, by, oz, 4, y, 4, Blocks.OAK_FENCE.defaultBlockState());
        }
        // Solid timber-and-wool awning roof at y=3
        for (int lx = 0; lx < 5; lx++) {
            for (int lz = 0; lz < 5; lz++) {
                boolean rim = lx == 0 || lx == 4 || lz == 0 || lz == 4;
                put(out, ox, by, oz, lx, 3, lz,
                        rim ? Blocks.BROWN_WOOL.defaultBlockState() : Blocks.OAK_PLANKS.defaultBlockState());
            }
        }
        // Granary CHEST (settlement:granary POI) + hay + decorated pot (zero BARREL!)
        put(out, ox, by, oz, 2, 1, 2, Blocks.CHEST.defaultBlockState());
        put(out, ox, by, oz, 1, 1, 3, Blocks.HAY_BLOCK.defaultBlockState());
        put(out, ox, by, oz, 3, 1, 3, Blocks.HAY_BLOCK.defaultBlockState());
        put(out, ox, by, oz, 3, 2, 3, Blocks.HAY_BLOCK.defaultBlockState());
        put(out, ox, by, oz, 1, 1, 1, Blocks.DECORATED_POT.defaultBlockState());
        // Hangs directly below solid (2, 3, 1) OAK_PLANKS
        put(out, ox, by, oz, 2, 2, 1, Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true));
    }

    private static void paintRoad(
            Map<IntPos, BlockState> out,
            SettlementSite site,
            WfcTownGrid grid,
            int gx,
            int gz,
            int ox,
            int by,
            int oz,
            BlockState main,
            BlockState trim,
            Block stairBlock,
            boolean lamp,
            boolean grand
    ) {
        fillFloor(out, ox, by, oz, grand ? Blocks.STONE_BRICKS.defaultBlockState() : Blocks.GRASS_BLOCK.defaultBlockState());
        for (int lx = 0; lx < 5; lx++) {
            for (int lz = 0; lz < 5; lz++) {
                if ((lx >= 1 && lx <= 3) || (lz >= 1 && lz <= 3)) {
                    put(out, ox, by, oz, lx, 0, lz, (lx == 2 || lz == 2) ? main : trim);
                }
            }
        }
        // Automatic walkable stairs on parcel borders whenever neighboring parcel steps up by +1..+2!
        addBorderStairIfHigher(out, site, grid, gx, gz - 1, by, ox, oz, Direction.NORTH, stairBlock);
        addBorderStairIfHigher(out, site, grid, gx, gz + 1, by, ox, oz, Direction.SOUTH, stairBlock);
        addBorderStairIfHigher(out, site, grid, gx - 1, gz, by, ox, oz, Direction.WEST, stairBlock);
        addBorderStairIfHigher(out, site, grid, gx + 1, gz, by, ox, oz, Direction.EAST, stairBlock);

        if (lamp && ((gx + gz) % 2 == 0)) {
            if (grand) {
                put(out, ox, by, oz, 0, 1, 0, Blocks.STONE_BRICK_WALL.defaultBlockState());
                put(out, ox, by, oz, 0, 2, 0, Blocks.STONE_BRICK_WALL.defaultBlockState());
                put(out, ox, by, oz, 0, 3, 0, Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, false));
                put(out, ox, by, oz, 4, 1, 4, Blocks.POTTED_POPPY.defaultBlockState());
            } else {
                put(out, ox, by, oz, 0, 1, 0, Blocks.OAK_FENCE.defaultBlockState());
                put(out, ox, by, oz, 0, 2, 0, Blocks.OAK_FENCE.defaultBlockState());
                put(out, ox, by, oz, 0, 3, 0, Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, false));
            }
        }
    }

    private static void addBorderStairIfHigher(
            Map<IntPos, BlockState> out,
            SettlementSite site,
            WfcTownGrid grid,
            int ngx,
            int ngz,
            int by,
            int ox,
            int oz,
            Direction towardNeighbor,
            Block stairBlock
    ) {
        if (ngx < 0 || ngx >= grid.width() || ngz < 0 || ngz >= grid.depth()) {
            return;
        }
        int diff = site.cellY(ngx, ngz) - by;
        if (diff <= 0) {
            return;
        }
        BlockState stair = stairBlock.defaultBlockState().setValue(StairBlock.FACING, towardNeighbor);
        switch (towardNeighbor) {
            case NORTH -> {
                for (int lx = 1; lx <= 3; lx++) {
                    put(out, ox, by, oz, lx, 1, 0, stair);
                    if (diff >= 2) {
                        put(out, ox, by, oz, lx, 1, 1, stair);
                        put(out, ox, by, oz, lx, 1, 0, Blocks.COBBLESTONE.defaultBlockState());
                        put(out, ox, by, oz, lx, 2, 0, stair);
                    }
                }
            }
            case SOUTH -> {
                for (int lx = 1; lx <= 3; lx++) {
                    put(out, ox, by, oz, lx, 1, 4, stair);
                    if (diff >= 2) {
                        put(out, ox, by, oz, lx, 1, 3, stair);
                        put(out, ox, by, oz, lx, 1, 4, Blocks.COBBLESTONE.defaultBlockState());
                        put(out, ox, by, oz, lx, 2, 4, stair);
                    }
                }
            }
            case WEST -> {
                for (int lz = 1; lz <= 3; lz++) {
                    put(out, ox, by, oz, 0, 1, lz, stair);
                    if (diff >= 2) {
                        put(out, ox, by, oz, 1, 1, lz, stair);
                        put(out, ox, by, oz, 0, 1, lz, Blocks.COBBLESTONE.defaultBlockState());
                        put(out, ox, by, oz, 0, 2, lz, stair);
                    }
                }
            }
            case EAST -> {
                for (int lz = 1; lz <= 3; lz++) {
                    put(out, ox, by, oz, 4, 1, lz, stair);
                    if (diff >= 2) {
                        put(out, ox, by, oz, 3, 1, lz, stair);
                        put(out, ox, by, oz, 4, 1, lz, Blocks.COBBLESTONE.defaultBlockState());
                        put(out, ox, by, oz, 4, 2, lz, stair);
                    }
                }
            }
            default -> {
            }
        }
    }

    private static void paintPalisadeWatch(
            Map<IntPos, BlockState> out, WfcTownGrid grid, int gx, int gz, int ox, int by, int oz) {
        fillFloor(out, ox, by, oz, Blocks.GRASS_BLOCK.defaultBlockState());
        boolean northEdge = gz == 0;
        boolean southEdge = gz == grid.depth() - 1;
        boolean westEdge = gx == 0;
        boolean eastEdge = gx == grid.width() - 1;
        boolean isCorner = (northEdge || southEdge) && (westEdge || eastEdge);

        if (isCorner) {
            // Corner wooden watchtower post
            for (int y = 1; y <= 3; y++) {
                put(out, ox, by, oz, 1, y, 1, Blocks.OAK_LOG.defaultBlockState());
                put(out, ox, by, oz, 3, y, 1, Blocks.OAK_LOG.defaultBlockState());
                put(out, ox, by, oz, 1, y, 3, Blocks.OAK_LOG.defaultBlockState());
                put(out, ox, by, oz, 3, y, 3, Blocks.OAK_LOG.defaultBlockState());
            }
            for (int lx = 1; lx <= 3; lx++) {
                for (int lz = 1; lz <= 3; lz++) {
                    put(out, ox, by, oz, lx, 3, lz, Blocks.OAK_PLANKS.defaultBlockState());
                    if (lx == 1 || lx == 3 || lz == 1 || lz == 3) {
                        put(out, ox, by, oz, lx, 4, lz, Blocks.OAK_FENCE.defaultBlockState());
                    }
                }
            }
            put(out, ox, by, oz, 2, 4, 2, Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, false));
        } else if (northEdge || southEdge) {
            for (int lx = 0; lx < 5; lx++) {
                BlockState post = (lx % 2 == 0) ? Blocks.OAK_LOG.defaultBlockState() : Blocks.OAK_FENCE.defaultBlockState();
                put(out, ox, by, oz, lx, 1, 2, post);
                put(out, ox, by, oz, lx, 2, 2, Blocks.OAK_FENCE.defaultBlockState());
            }
            put(out, ox, by, oz, 2, 3, 2, Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, false));
        } else {
            for (int lz = 0; lz < 5; lz++) {
                BlockState post = (lz % 2 == 0) ? Blocks.OAK_LOG.defaultBlockState() : Blocks.OAK_FENCE.defaultBlockState();
                put(out, ox, by, oz, 2, 1, lz, post);
                put(out, ox, by, oz, 2, 2, lz, Blocks.OAK_FENCE.defaultBlockState());
            }
            put(out, ox, by, oz, 2, 3, 2, Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, false));
        }
    }

    private static void paintWellPlaza(Map<IntPos, BlockState> out, int ox, int by, int oz) {
        fillFloor(out, ox, by, oz, Blocks.COBBLESTONE.defaultBlockState());
        // Contained 3x3 stone-brick well basin with water at center (2, 1, 2)
        for (int lx = 1; lx <= 3; lx++) {
            for (int lz = 1; lz <= 3; lz++) {
                put(out, ox, by, oz, lx, 1, lz, (lx == 2 && lz == 2)
                        ? Blocks.WATER.defaultBlockState()
                        : Blocks.STONE_BRICKS.defaultBlockState());
            }
        }
        // Timber posts & solid-center pitched canopy so hanging lantern has full solid block above it!
        for (int y = 2; y <= 3; y++) {
            put(out, ox, by, oz, 1, y, 1, Blocks.OAK_FENCE.defaultBlockState());
            put(out, ox, by, oz, 3, y, 1, Blocks.OAK_FENCE.defaultBlockState());
            put(out, ox, by, oz, 1, y, 3, Blocks.OAK_FENCE.defaultBlockState());
            put(out, ox, by, oz, 3, y, 3, Blocks.OAK_FENCE.defaultBlockState());
        }
        BlockState topSlab = Blocks.SPRUCE_SLAB.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.TOP);
        for (int lx = 1; lx <= 3; lx++) {
            for (int lz = 1; lz <= 3; lz++) {
                put(out, ox, by, oz, lx, 4, lz,
                        (lx == 2 && lz == 2) ? Blocks.SPRUCE_PLANKS.defaultBlockState() : topSlab);
            }
        }
        put(out, ox, by, oz, 2, 5, 2, Blocks.SPRUCE_SLAB.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.BOTTOM));
        // Hangs below solid (2, 4, 2) SPRUCE_PLANKS!
        put(out, ox, by, oz, 2, 3, 2, Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true));
        // Floor-mounted village meeting bell & corner flower planters
        put(out, ox, by, oz, 0, 1, 2, Blocks.BELL.defaultBlockState().setValue(BellBlock.ATTACHMENT, BellAttachType.FLOOR));
        put(out, ox, by, oz, 0, 1, 0, Blocks.POTTED_POPPY.defaultBlockState());
        put(out, ox, by, oz, 4, 1, 4, Blocks.POTTED_DANDELION.defaultBlockState());
    }

    private static void paintTimberCottage(
            Map<IntPos, BlockState> out, int ox, int by, int oz, boolean twoStory, int variant) {
        fillFloor(out, ox, by, oz, Blocks.COBBLESTONE.defaultBlockState());
        for (int lx = 1; lx <= 3; lx++) {
            for (int lz = 1; lz <= 3; lz++) {
                put(out, ox, by, oz, lx, 0, lz, Blocks.OAK_PLANKS.defaultBlockState());
            }
        }
        int wallTop = twoStory ? 6 : 3;
        BlockState upperWall = (variant % 2 == 0)
                ? Blocks.WHITE_TERRACOTTA.defaultBlockState()
                : Blocks.SPRUCE_PLANKS.defaultBlockState();
        for (int y = 1; y <= wallTop; y++) {
            BlockState wall = (y <= 3) ? Blocks.OAK_PLANKS.defaultBlockState() : upperWall;
            for (int lx = 0; lx < 5; lx++) {
                for (int lz = 0; lz < 5; lz++) {
                    boolean border = lx == 0 || lx == 4 || lz == 0 || lz == 4;
                    if (!border) {
                        if (twoStory && y == 4) {
                            put(out, ox, by, oz, lx, y, lz, Blocks.OAK_PLANKS.defaultBlockState());
                        }
                        continue;
                    }
                    boolean corner = (lx == 0 || lx == 4) && (lz == 0 || lz == 4);
                    if (corner) {
                        put(out, ox, by, oz, lx, y, lz, Blocks.OAK_LOG.defaultBlockState());
                    } else if (lx == 2 && lz == 0 && y <= 2) {
                        // Doorway (populated below with real OAK_DOOR)
                    } else if ((y == 2 || y == 5) && (lx == 2 || lz == 2)) {
                        put(out, ox, by, oz, lx, y, lz, Blocks.GLASS_PANE.defaultBlockState());
                    } else {
                        put(out, ox, by, oz, lx, y, lz, wall);
                    }
                }
            }
        }
        // Solid ceiling joist beam across the top wall level so hanging lanterns NEVER float!
        for (int lz = 1; lz <= 3; lz++) {
            put(out, ox, by, oz, 2, wallTop + 1, lz, Blocks.OAK_PLANKS.defaultBlockState());
        }
        putDoor(out, ox, by, oz, 2, 1, 0, Direction.SOUTH, Blocks.OAK_DOOR);
        putBed(out, ox, by, oz, 1, 1, 2, Direction.SOUTH, Blocks.RED_BED);
        put(out, ox, by, oz, 3, 1, 1, Blocks.CRAFTING_TABLE.defaultBlockState());

        if (twoStory) {
            // Functional ladder climbing up the east interior wall to the second story
            put(out, ox, by, oz, 3, 4, 3, Blocks.AIR.defaultBlockState());
            for (int y = 1; y <= 4; y++) {
                put(out, ox, by, oz, 3, y, 3, Blocks.LADDER.defaultBlockState().setValue(LadderBlock.FACING, Direction.WEST));
            }
            // Ground ceiling lantern hangs under solid (2, 4, 2) OAK_PLANKS
            put(out, ox, by, oz, 2, 3, 2, Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true));
            // Upper story bed, bookshelf & hanging lantern under solid (2, 7, 2) beam!
            putBed(out, ox, by, oz, 1, 5, 2, Direction.SOUTH, Blocks.BLUE_BED);
            put(out, ox, by, oz, 3, 5, 1, Blocks.BOOKSHELF.defaultBlockState());
            put(out, ox, by, oz, 2, 6, 2, Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true));
        } else {
            // Hangs under solid (2, 4, 2) ceiling beam!
            put(out, ox, by, oz, 2, 3, 2, Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true));
        }

        Block stair = (variant % 2 == 0) ? Blocks.OAK_STAIRS : Blocks.SPRUCE_STAIRS;
        BlockState ridge = (variant % 2 == 0)
                ? Blocks.OAK_PLANKS.defaultBlockState()
                : Blocks.SPRUCE_PLANKS.defaultBlockState();
        BlockState gable = twoStory ? upperWall : Blocks.OAK_PLANKS.defaultBlockState();
        paintGabledRoof(out, ox, by, oz, wallTop + 1, stair, ridge, gable);
    }

    private static void paintGranaryBarn(Map<IntPos, BlockState> out, int ox, int by, int oz) {
        fillFloor(out, ox, by, oz, Blocks.COBBLESTONE.defaultBlockState());
        for (int y = 1; y <= 3; y++) {
            for (int lx = 0; lx < 5; lx++) {
                for (int lz = 0; lz < 5; lz++) {
                    boolean border = lx == 0 || lx == 4 || lz == 0 || lz == 4;
                    if (!border) {
                        continue;
                    }
                    boolean corner = (lx == 0 || lx == 4) && (lz == 0 || lz == 4);
                    if (corner) {
                        put(out, ox, by, oz, lx, y, lz, Blocks.SPRUCE_LOG.defaultBlockState());
                    } else if (lx == 2 && lz == 0 && y <= 2) {
                        // Wide barn doorway
                    } else if (y == 2 && (lx == 0 || lx == 4) && lz == 2) {
                        put(out, ox, by, oz, lx, y, lz, Blocks.OAK_FENCE.defaultBlockState());
                    } else {
                        put(out, ox, by, oz, lx, y, lz, Blocks.OAK_PLANKS.defaultBlockState());
                    }
                }
            }
        }
        // Solid ridge ceiling beam at y=4 for hanging lantern
        for (int lz = 1; lz <= 3; lz++) {
            put(out, ox, by, oz, 2, 4, lz, Blocks.SPRUCE_PLANKS.defaultBlockState());
        }
        putDoor(out, ox, by, oz, 2, 1, 0, Direction.SOUTH, Blocks.SPRUCE_DOOR);
        // Granary CHEST (granary_keeper POI!) + hay stacks
        put(out, ox, by, oz, 2, 1, 2, Blocks.CHEST.defaultBlockState());
        put(out, ox, by, oz, 1, 1, 3, Blocks.HAY_BLOCK.defaultBlockState());
        put(out, ox, by, oz, 3, 1, 3, Blocks.HAY_BLOCK.defaultBlockState());
        put(out, ox, by, oz, 3, 2, 3, Blocks.HAY_BLOCK.defaultBlockState());
        put(out, ox, by, oz, 1, 2, 3, Blocks.HAY_BLOCK.defaultBlockState());
        put(out, ox, by, oz, 2, 3, 2, Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true));
        paintGabledRoof(out, ox, by, oz, 4, Blocks.SPRUCE_STAIRS,
                Blocks.SPRUCE_PLANKS.defaultBlockState(), Blocks.OAK_PLANKS.defaultBlockState());
    }

    private static void paintFarmPlot(Map<IntPos, BlockState> out, int ox, int by, int oz, int variant) {
        BlockState crop = switch (variant) {
            case 0, 1 -> Blocks.WHEAT.defaultBlockState().setValue(CropBlock.AGE, 7);
            case 2 -> Blocks.CARROTS.defaultBlockState().setValue(CropBlock.AGE, 7);
            default -> Blocks.POTATOES.defaultBlockState().setValue(CropBlock.AGE, 7);
        };
        BlockState waterloggedSlab = Blocks.OAK_SLAB.defaultBlockState()
                .setValue(SlabBlock.TYPE, SlabType.TOP)
                .setValue(SlabBlock.WATERLOGGED, true);
        for (int lx = 0; lx < 5; lx++) {
            for (int lz = 0; lz < 5; lz++) {
                if (lx == 2 && lz == 2) {
                    // Waterlogged top slab hydrates all 8 surrounding farmland tiles & stays walkable!
                    put(out, ox, by, oz, lx, 0, lz, waterloggedSlab);
                } else if (lx >= 1 && lx <= 3 && lz >= 1 && lz <= 3) {
                    put(out, ox, by, oz, lx, 0, lz, Blocks.FARMLAND.defaultBlockState());
                    put(out, ox, by, oz, lx, 1, lz, crop);
                } else {
                    put(out, ox, by, oz, lx, 0, lz, Blocks.GRASS_BLOCK.defaultBlockState());
                }
            }
        }
        put(out, ox, by, oz, 0, 1, 0, Blocks.OAK_FENCE.defaultBlockState());
        put(out, ox, by, oz, 4, 1, 0, Blocks.OAK_FENCE.defaultBlockState());
        put(out, ox, by, oz, 0, 1, 4, Blocks.OAK_FENCE.defaultBlockState());
        // Farmer job site POI!
        put(out, ox, by, oz, 4, 1, 4, Blocks.COMPOSTER.defaultBlockState());
        put(out, ox, by, oz, 0, 2, 0, Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, false));
    }

    private static void paintMarketSquare(Map<IntPos, BlockState> out, int ox, int by, int oz) {
        fillFloor(out, ox, by, oz, Blocks.STONE_BRICKS.defaultBlockState());
        // Striped market awning stalls on West and East edges
        for (int lz = 1; lz <= 3; lz++) {
            put(out, ox, by, oz, 0, 1, lz, Blocks.OAK_FENCE.defaultBlockState());
            put(out, ox, by, oz, 0, 2, lz, Blocks.OAK_FENCE.defaultBlockState());
            put(out, ox, by, oz, 0, 3, lz, (lz == 2) ? Blocks.WHITE_WOOL.defaultBlockState() : Blocks.RED_WOOL.defaultBlockState());
            put(out, ox, by, oz, 1, 3, lz, (lz == 2) ? Blocks.RED_WOOL.defaultBlockState() : Blocks.WHITE_WOOL.defaultBlockState());

            put(out, ox, by, oz, 4, 1, lz, Blocks.OAK_FENCE.defaultBlockState());
            put(out, ox, by, oz, 4, 2, lz, Blocks.OAK_FENCE.defaultBlockState());
            put(out, ox, by, oz, 4, 3, lz, (lz == 2) ? Blocks.WHITE_WOOL.defaultBlockState() : Blocks.YELLOW_WOOL.defaultBlockState());
            put(out, ox, by, oz, 3, 3, lz, (lz == 2) ? Blocks.YELLOW_WOOL.defaultBlockState() : Blocks.WHITE_WOOL.defaultBlockState());
        }
        // Rich merchant workstations (zero BARREL!)
        put(out, ox, by, oz, 1, 1, 2, Blocks.CHEST.defaultBlockState());
        put(out, ox, by, oz, 3, 1, 2, Blocks.LOOM.defaultBlockState());
        put(out, ox, by, oz, 1, 1, 1, Blocks.STONECUTTER.defaultBlockState());
        put(out, ox, by, oz, 3, 1, 3, Blocks.DECORATED_POT.defaultBlockState());
        // Central stone pedestal + floor-mounted market bell
        put(out, ox, by, oz, 2, 1, 2, Blocks.CHISELED_STONE_BRICKS.defaultBlockState());
        put(out, ox, by, oz, 2, 2, 2, Blocks.BELL.defaultBlockState().setValue(BellBlock.ATTACHMENT, BellAttachType.FLOOR));
        // Properly supported lanterns hanging under the solid wool stall canopies!
        put(out, ox, by, oz, 1, 2, 2, Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true));
        put(out, ox, by, oz, 3, 2, 2, Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true));
    }

    private static void paintSmithyWorkshop(Map<IntPos, BlockState> out, int ox, int by, int oz) {
        fillFloor(out, ox, by, oz, Blocks.STONE_BRICKS.defaultBlockState());
        for (int y = 1; y <= 3; y++) {
            for (int lx = 0; lx < 5; lx++) {
                for (int lz = 0; lz < 5; lz++) {
                    boolean border = lx == 0 || lx == 4 || lz == 0 || lz == 4;
                    if (!border) {
                        continue;
                    }
                    if (lx == 2 && lz == 0 && y <= 2) {
                        continue;
                    }
                    if (y == 2 && (lx == 0 || lx == 4) && lz == 2) {
                        put(out, ox, by, oz, lx, y, lz, Blocks.IRON_BARS.defaultBlockState());
                    } else {
                        put(out, ox, by, oz, lx, y, lz, Blocks.STONE_BRICKS.defaultBlockState());
                    }
                }
            }
        }
        // Solid ceiling joist beam for interior lantern
        for (int lz = 1; lz <= 3; lz++) {
            put(out, ox, by, oz, 2, 4, lz, Blocks.STONE_BRICKS.defaultBlockState());
        }
        putDoor(out, ox, by, oz, 2, 1, 0, Direction.SOUTH, Blocks.SPRUCE_DOOR);
        put(out, ox, by, oz, 1, 1, 3, Blocks.ANVIL.defaultBlockState());
        put(out, ox, by, oz, 1, 1, 2, Blocks.LAVA_CAULDRON.defaultBlockState());
        put(out, ox, by, oz, 2, 3, 2, Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true));
        // Place gabled roof BEFORE the chimney so the chimney rises continuously through the roof!
        paintGabledRoof(out, ox, by, oz, 4, Blocks.DEEPSLATE_TILE_STAIRS,
                Blocks.DEEPSLATE_TILES.defaultBlockState(), Blocks.STONE_BRICKS.defaultBlockState());
        // Intact forge & cobblestone chimney stack rising proudly above the roof
        put(out, ox, by, oz, 3, 1, 3, Blocks.BLAST_FURNACE.defaultBlockState());
        for (int y = 2; y <= 7; y++) {
            put(out, ox, by, oz, 3, y, 3, Blocks.COBBLESTONE.defaultBlockState());
        }
        put(out, ox, by, oz, 3, 8, 3, Blocks.COBBLESTONE_WALL.defaultBlockState());
    }

    private static void paintBakeryTavern(Map<IntPos, BlockState> out, int ox, int by, int oz) {
        fillFloor(out, ox, by, oz, Blocks.OAK_PLANKS.defaultBlockState());
        for (int y = 1; y <= 3; y++) {
            for (int lx = 0; lx < 5; lx++) {
                for (int lz = 0; lz < 5; lz++) {
                    boolean border = lx == 0 || lx == 4 || lz == 0 || lz == 4;
                    if (!border) {
                        continue;
                    }
                    boolean corner = (lx == 0 || lx == 4) && (lz == 0 || lz == 4);
                    if (corner) {
                        put(out, ox, by, oz, lx, y, lz, Blocks.SPRUCE_LOG.defaultBlockState());
                    } else if (lx == 2 && lz == 0 && y <= 2) {
                        // Tavern entrance
                    } else if (y == 2 && (lx == 2 || lz == 2)) {
                        put(out, ox, by, oz, lx, y, lz, Blocks.GLASS_PANE.defaultBlockState());
                    } else {
                        put(out, ox, by, oz, lx, y, lz,
                                (y == 1) ? Blocks.COBBLESTONE.defaultBlockState() : Blocks.WHITE_TERRACOTTA.defaultBlockState());
                    }
                }
            }
        }
        for (int lz = 1; lz <= 3; lz++) {
            put(out, ox, by, oz, 2, 4, lz, Blocks.SPRUCE_PLANKS.defaultBlockState());
        }
        putDoor(out, ox, by, oz, 2, 1, 0, Direction.SOUTH, Blocks.OAK_DOOR);
        // Butcher/Baker SMOKER POI + warm dining corner
        put(out, ox, by, oz, 3, 1, 3, Blocks.SMOKER.defaultBlockState());
        put(out, ox, by, oz, 1, 1, 3, Blocks.OAK_STAIRS.defaultBlockState().setValue(StairBlock.FACING, Direction.SOUTH));
        put(out, ox, by, oz, 1, 1, 2, Blocks.OAK_FENCE.defaultBlockState());
        put(out, ox, by, oz, 1, 2, 2, Blocks.OAK_PRESSURE_PLATE.defaultBlockState());
        put(out, ox, by, oz, 3, 1, 1, Blocks.CHEST.defaultBlockState());
        put(out, ox, by, oz, 2, 3, 2, Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true));
        paintGabledRoof(out, ox, by, oz, 4, Blocks.SPRUCE_STAIRS,
                Blocks.SPRUCE_PLANKS.defaultBlockState(), Blocks.WHITE_TERRACOTTA.defaultBlockState());
        // Brick bakery chimney rising cleanly above the roof
        for (int y = 2; y <= 7; y++) {
            put(out, ox, by, oz, 3, y, 3, Blocks.BRICKS.defaultBlockState());
        }
    }

    private static void paintGuildhall(Map<IntPos, BlockState> out, int ox, int by, int oz) {
        fillFloor(out, ox, by, oz, Blocks.POLISHED_ANDESITE.defaultBlockState());
        for (int y = 1; y <= 4; y++) {
            for (int lx = 0; lx < 5; lx++) {
                for (int lz = 0; lz < 5; lz++) {
                    boolean border = lx == 0 || lx == 4 || lz == 0 || lz == 4;
                    if (!border) {
                        continue;
                    }
                    boolean corner = (lx == 0 || lx == 4) && (lz == 0 || lz == 4);
                    if (corner) {
                        put(out, ox, by, oz, lx, y, lz, Blocks.CHISELED_STONE_BRICKS.defaultBlockState());
                    } else if (lx == 2 && lz == 0 && y <= 2) {
                        // Guild entrance
                    } else if ((y == 2 || y == 3) && (lx == 2 || lz == 2)) {
                        put(out, ox, by, oz, lx, y, lz, Blocks.LIGHT_BLUE_STAINED_GLASS_PANE.defaultBlockState());
                    } else {
                        put(out, ox, by, oz, lx, y, lz, Blocks.STONE_BRICKS.defaultBlockState());
                    }
                }
            }
        }
        for (int lz = 1; lz <= 3; lz++) {
            put(out, ox, by, oz, 2, 5, lz, Blocks.STONE_BRICKS.defaultBlockState());
        }
        putDoor(out, ox, by, oz, 2, 1, 0, Direction.SOUTH, Blocks.SPRUCE_DOOR);
        // Librarian + Cartographer + Mason POIs!
        put(out, ox, by, oz, 1, 1, 3, Blocks.BOOKSHELF.defaultBlockState());
        put(out, ox, by, oz, 1, 2, 3, Blocks.BOOKSHELF.defaultBlockState());
        put(out, ox, by, oz, 2, 1, 3, Blocks.LECTERN.defaultBlockState());
        put(out, ox, by, oz, 3, 1, 3, Blocks.CARTOGRAPHY_TABLE.defaultBlockState());
        put(out, ox, by, oz, 1, 1, 1, Blocks.STONECUTTER.defaultBlockState());
        // Iron chain + hanging lantern from solid (2, 5, 2) ceiling beam
        put(out, ox, by, oz, 2, 4, 2, Blocks.IRON_CHAIN.defaultBlockState());
        put(out, ox, by, oz, 2, 3, 2, Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true));
        paintGabledRoof(out, ox, by, oz, 5, Blocks.DEEPSLATE_TILE_STAIRS,
                Blocks.DEEPSLATE_TILES.defaultBlockState(), Blocks.STONE_BRICKS.defaultBlockState());
    }

    private static void paintStoneManor(Map<IntPos, BlockState> out, int ox, int by, int oz, int variant) {
        fillFloor(out, ox, by, oz, Blocks.STONE_BRICKS.defaultBlockState());
        for (int y = 1; y <= 7; y++) {
            for (int lx = 0; lx < 5; lx++) {
                for (int lz = 0; lz < 5; lz++) {
                    boolean border = lx == 0 || lx == 4 || lz == 0 || lz == 4;
                    if (!border) {
                        if (y == 4) {
                            put(out, ox, by, oz, lx, y, lz, Blocks.OAK_PLANKS.defaultBlockState());
                        }
                        continue;
                    }
                    boolean corner = (lx == 0 || lx == 4) && (lz == 0 || lz == 4);
                    if (corner) {
                        put(out, ox, by, oz, lx, y, lz, Blocks.CHISELED_STONE_BRICKS.defaultBlockState());
                    } else if (lx == 2 && lz == 0 && y <= 2) {
                        // Manor doorway
                    } else if ((y == 2 || y == 5) && (lx == 2 || lz == 2)) {
                        put(out, ox, by, oz, lx, y, lz, Blocks.GLASS_PANE.defaultBlockState());
                    } else {
                        put(out, ox, by, oz, lx, y, lz, Blocks.STONE_BRICKS.defaultBlockState());
                    }
                }
            }
        }
        // Solid top ceiling beam at y=8 for upper lantern
        for (int lz = 1; lz <= 3; lz++) {
            put(out, ox, by, oz, 2, 8, lz, Blocks.STONE_BRICKS.defaultBlockState());
        }
        putDoor(out, ox, by, oz, 2, 1, 0, Direction.SOUTH, Blocks.SPRUCE_DOOR);
        putBed(out, ox, by, oz, 1, 1, 2, Direction.SOUTH, variant % 2 == 0 ? Blocks.BLUE_BED : Blocks.WHITE_BED);
        put(out, ox, by, oz, 3, 1, 1, Blocks.BOOKSHELF.defaultBlockState());
        put(out, ox, by, oz, 3, 4, 3, Blocks.AIR.defaultBlockState());
        for (int y = 1; y <= 4; y++) {
            put(out, ox, by, oz, 3, y, 3, Blocks.LADDER.defaultBlockState().setValue(LadderBlock.FACING, Direction.WEST));
        }
        putBed(out, ox, by, oz, 1, 5, 2, Direction.SOUTH, Blocks.RED_BED);
        put(out, ox, by, oz, 2, 3, 2, Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true));
        put(out, ox, by, oz, 2, 7, 2, Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true));
        paintGabledRoof(out, ox, by, oz, 8, Blocks.DEEPSLATE_TILE_STAIRS,
                Blocks.DEEPSLATE_TILES.defaultBlockState(), Blocks.STONE_BRICKS.defaultBlockState());
    }

    /**
     * Center parcel of the monumental {@code 3x3}-module ({@code 15x15} block) Gothic Cathedral:
     * sanctuary floor, altar, chain chandelier, vaulted crossing dome, and soaring 20-block bell spire.
     */
    private static void paintCathedralNave(Map<IntPos, BlockState> out, int ox, int by, int oz) {
        fillFloor(out, ox, by, oz, Blocks.CHISELED_STONE_BRICKS.defaultBlockState());
        // Red carpet nave crossing
        for (int i = 0; i < 5; i++) {
            put(out, ox, by, oz, i, 1, 2, Blocks.RED_CARPET.defaultBlockState());
            put(out, ox, by, oz, 2, 1, i, Blocks.RED_CARPET.defaultBlockState());
        }
        // Four grand crossing pillars rising to the vaulted ceiling (y=1..10)
        for (int y = 1; y <= 10; y++) {
            put(out, ox, by, oz, 0, y, 0, Blocks.CHISELED_STONE_BRICKS.defaultBlockState());
            put(out, ox, by, oz, 4, y, 0, Blocks.CHISELED_STONE_BRICKS.defaultBlockState());
            put(out, ox, by, oz, 0, y, 4, Blocks.CHISELED_STONE_BRICKS.defaultBlockState());
            put(out, ox, by, oz, 4, y, 4, Blocks.CHISELED_STONE_BRICKS.defaultBlockState());
        }
        // Vaulted stone crossing ceiling at y=10
        for (int lx = 0; lx < 5; lx++) {
            for (int lz = 0; lz < 5; lz++) {
                put(out, ox, by, oz, lx, 10, lz, Blocks.STONE_BRICKS.defaultBlockState());
            }
        }
        // Iron-chain chandelier suspended from solid ceiling (2, 10, 2)
        for (int y = 9; y >= 7; y--) {
            put(out, ox, by, oz, 2, y, 2, Blocks.IRON_CHAIN.defaultBlockState());
        }
        put(out, ox, by, oz, 2, 6, 2, Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true));

        // Central gilded altar pedestal (overwrite center carpet cleanly)
        put(out, ox, by, oz, 2, 1, 2, Blocks.CHISELED_STONE_BRICKS.defaultBlockState());
        put(out, ox, by, oz, 2, 2, 2, Blocks.LECTERN.defaultBlockState());

        // Towering Gothic Bell Tower & Belfry (y=11..15)
        for (int y = 11; y <= 15; y++) {
            for (int lx = 0; lx < 5; lx++) {
                for (int lz = 0; lz < 5; lz++) {
                    boolean border = lx == 0 || lx == 4 || lz == 0 || lz == 4;
                    if (!border) {
                        continue;
                    }
                    boolean corner = (lx == 0 || lx == 4) && (lz == 0 || lz == 4);
                    if (corner) {
                        put(out, ox, by, oz, lx, y, lz, Blocks.CHISELED_STONE_BRICKS.defaultBlockState());
                    } else if ((lx == 2 || lz == 2) && y >= 12 && y <= 14) {
                        // Open arched belfry lancets on all 4 sides
                    } else {
                        put(out, ox, by, oz, lx, y, lz, Blocks.STONE_BRICKS.defaultBlockState());
                    }
                }
            }
        }
        // Belfry roof deck at y=16 with ceiling-hung cathedral BELL at (2, 15, 2) under solid (2, 16, 2)!
        for (int lx = 0; lx < 5; lx++) {
            for (int lz = 0; lz < 5; lz++) {
                put(out, ox, by, oz, lx, 16, lz, Blocks.DEEPSLATE_TILES.defaultBlockState());
            }
        }
        put(out, ox, by, oz, 2, 15, 2, Blocks.BELL.defaultBlockState().setValue(BellBlock.ATTACHMENT, BellAttachType.CEILING));

        // Soaring pyramidal spire & golden lantern finial (y=17..21)
        for (int lx = 1; lx <= 3; lx++) {
            for (int lz = 1; lz <= 3; lz++) {
                put(out, ox, by, oz, lx, 17, lz, Blocks.DEEPSLATE_TILES.defaultBlockState());
            }
        }
        put(out, ox, by, oz, 2, 18, 2, Blocks.CHISELED_STONE_BRICKS.defaultBlockState());
        put(out, ox, by, oz, 2, 19, 2, Blocks.GOLD_BLOCK.defaultBlockState());
        put(out, ox, by, oz, 2, 20, 2, Blocks.STONE_BRICK_WALL.defaultBlockState());
        put(out, ox, by, oz, 2, 21, 2, Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, false));
    }

    /**
     * Directional outer wing or corner buttress tower of the monumental {@code 3x3}-module Gothic Cathedral.
     */
    private static void paintCathedralWing(
            Map<IntPos, BlockState> out, WfcTownGrid grid, int gx, int gz, int ox, int by, int oz) {
        int dx = gx - grid.centerX();
        int dz = gz - grid.centerZ();
        fillFloor(out, ox, by, oz, Blocks.STONE_BRICKS.defaultBlockState());

        boolean isCorner = dx != 0 && dz != 0;
        if (isCorner) {
            // Corner Gothic buttress tower (y=1..11) with stained glass & crenellated parapet
            for (int y = 1; y <= 10; y++) {
                for (int lx = 0; lx < 5; lx++) {
                    for (int lz = 0; lz < 5; lz++) {
                        boolean border = lx == 0 || lx == 4 || lz == 0 || lz == 4;
                        if (!border) {
                            continue;
                        }
                        // Leave inward-facing corner edges open at y<=4 so interior nave flows smoothly
                        boolean innerNorth = dz > 0 && lz == 0;
                        boolean innerSouth = dz < 0 && lz == 4;
                        boolean innerWest = dx > 0 && lx == 0;
                        boolean innerEast = dx < 0 && lx == 4;
                        if ((innerNorth || innerSouth || innerWest || innerEast) && y <= 5) {
                            continue;
                        }
                        boolean corner = (lx == 0 || lx == 4) && (lz == 0 || lz == 4);
                        if (corner) {
                            put(out, ox, by, oz, lx, y, lz, Blocks.CHISELED_STONE_BRICKS.defaultBlockState());
                        } else if ((lx == 2 || lz == 2) && y >= 3 && y <= 7) {
                            put(out, ox, by, oz, lx, y, lz,
                                    (y % 2 == 0)
                                            ? Blocks.LIGHT_BLUE_STAINED_GLASS_PANE.defaultBlockState()
                                            : Blocks.PURPLE_STAINED_GLASS_PANE.defaultBlockState());
                        } else {
                            put(out, ox, by, oz, lx, y, lz, Blocks.STONE_BRICKS.defaultBlockState());
                        }
                    }
                }
            }
            for (int lx = 0; lx < 5; lx++) {
                for (int lz = 0; lz < 5; lz++) {
                    put(out, ox, by, oz, lx, 10, lz, Blocks.DEEPSLATE_TILES.defaultBlockState());
                    if ((lx == 0 || lx == 4 || lz == 0 || lz == 4) && ((lx + lz) % 2 == 0)) {
                        put(out, ox, by, oz, lx, 11, lz, Blocks.STONE_BRICK_WALL.defaultBlockState());
                    }
                }
            }
            put(out, ox, by, oz, 2, 11, 2, Blocks.CHISELED_STONE_BRICKS.defaultBlockState());
            put(out, ox, by, oz, 2, 12, 2, Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, false));
            return;
        }

        // Cardinal Transept / Portal Wing (faces outward toward N/S/E/W Grand Avenues)
        boolean northSouth = dx == 0;
        for (int y = 1; y <= 8; y++) {
            for (int lx = 0; lx < 5; lx++) {
                for (int lz = 0; lz < 5; lz++) {
                    boolean outerFace = (dz < 0 && lz == 0) || (dz > 0 && lz == 4)
                            || (dx < 0 && lx == 0) || (dx > 0 && lx == 4);
                    boolean sideWall = northSouth ? (lx == 0 || lx == 4) : (lz == 0 || lz == 4);
                    if (!outerFace && !sideWall) {
                        continue;
                    }
                    // Grand 3-wide, 4-high arched cathedral portal on the outer face!
                    if (outerFace && y <= 4 && (northSouth ? (lx >= 1 && lx <= 3) : (lz >= 1 && lz <= 3))) {
                        continue;
                    }
                    // Stained-glass rose window above the portal (y=5..7)
                    if (outerFace && y >= 5 && y <= 7 && (northSouth ? (lx >= 1 && lx <= 3) : (lz >= 1 && lz <= 3))) {
                        put(out, ox, by, oz, lx, y, lz,
                                (y == 6 && (lx == 2 || lz == 2))
                                        ? Blocks.YELLOW_STAINED_GLASS_PANE.defaultBlockState()
                                        : Blocks.LIGHT_BLUE_STAINED_GLASS_PANE.defaultBlockState());
                        continue;
                    }
                    // Side lancet windows
                    if (sideWall && !outerFace && y >= 3 && y <= 6 && (northSouth ? lz == 2 : lx == 2)) {
                        put(out, ox, by, oz, lx, y, lz, Blocks.LIGHT_BLUE_STAINED_GLASS_PANE.defaultBlockState());
                        continue;
                    }
                    put(out, ox, by, oz, lx, y, lz, Blocks.STONE_BRICKS.defaultBlockState());
                }
            }
        }
        // Red carpet runner + oak-stair cathedral pews along transept sides
        for (int i = 0; i < 5; i++) {
            if (northSouth) {
                put(out, ox, by, oz, 2, 1, i, Blocks.RED_CARPET.defaultBlockState());
                if (i == 1 || i == 3) {
                    put(out, ox, by, oz, 1, 1, i, Blocks.OAK_STAIRS.defaultBlockState().setValue(StairBlock.FACING, Direction.WEST));
                    put(out, ox, by, oz, 3, 1, i, Blocks.OAK_STAIRS.defaultBlockState().setValue(StairBlock.FACING, Direction.EAST));
                }
            } else {
                put(out, ox, by, oz, i, 1, 2, Blocks.RED_CARPET.defaultBlockState());
                if (i == 1 || i == 3) {
                    put(out, ox, by, oz, i, 1, 1, Blocks.OAK_STAIRS.defaultBlockState().setValue(StairBlock.FACING, Direction.NORTH));
                    put(out, ox, by, oz, i, 1, 3, Blocks.OAK_STAIRS.defaultBlockState().setValue(StairBlock.FACING, Direction.SOUTH));
                }
            }
        }
        // Vaulted stone ceiling + pitched deepslate transept roof aligned with wing axis
        for (int lx = 0; lx < 5; lx++) {
            for (int lz = 0; lz < 5; lz++) {
                put(out, ox, by, oz, lx, 8, lz, Blocks.STONE_BRICKS.defaultBlockState());
            }
        }
        put(out, ox, by, oz, 2, 7, 2, Blocks.IRON_CHAIN.defaultBlockState());
        put(out, ox, by, oz, 2, 6, 2, Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true));
        if (northSouth) {
            paintGabledRoof(out, ox, by, oz, 9, Blocks.DEEPSLATE_TILE_STAIRS,
                    Blocks.DEEPSLATE_TILES.defaultBlockState(), Blocks.STONE_BRICKS.defaultBlockState());
        } else {
            paintEastWestGabledRoof(out, ox, by, oz, 9, Blocks.DEEPSLATE_TILE_STAIRS,
                    Blocks.DEEPSLATE_TILES.defaultBlockState(), Blocks.STONE_BRICKS.defaultBlockState());
        }
    }

    /**
     * Fully enclosed civic stone fountain: continuous stone-brick basin rim around {@code lx/lz = 0,4}
     * guarantees zero water overflow onto adjacent streets.
     */
    private static void paintCivicFountain(Map<IntPos, BlockState> out, int ox, int by, int oz) {
        fillFloor(out, ox, by, oz, Blocks.STONE_BRICKS.defaultBlockState());
        // Continuous enclosed outer stone rim at y=1 so water NEVER escapes!
        for (int i = 0; i < 5; i++) {
            put(out, ox, by, oz, i, 1, 0, Blocks.STONE_BRICKS.defaultBlockState());
            put(out, ox, by, oz, i, 1, 4, Blocks.STONE_BRICKS.defaultBlockState());
            put(out, ox, by, oz, 0, 1, i, Blocks.STONE_BRICKS.defaultBlockState());
            put(out, ox, by, oz, 4, 1, i, Blocks.STONE_BRICKS.defaultBlockState());
        }
        // Contained 3x3 water pool inside the stone rim
        for (int lx = 1; lx <= 3; lx++) {
            for (int lz = 1; lz <= 3; lz++) {
                put(out, ox, by, oz, lx, 1, lz, (lx == 2 && lz == 2)
                        ? Blocks.CHISELED_STONE_BRICKS.defaultBlockState()
                        : Blocks.WATER.defaultBlockState());
            }
        }
        // Sculpted dry fountain spire & corner lanterns (no spilling top water!)
        put(out, ox, by, oz, 2, 2, 2, Blocks.CHISELED_STONE_BRICKS.defaultBlockState());
        put(out, ox, by, oz, 2, 3, 2, Blocks.STONE_BRICK_WALL.defaultBlockState());
        put(out, ox, by, oz, 2, 4, 2, Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, false));
        put(out, ox, by, oz, 0, 2, 0, Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, false));
        put(out, ox, by, oz, 4, 2, 0, Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, false));
        put(out, ox, by, oz, 0, 2, 4, Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, false));
        put(out, ox, by, oz, 4, 2, 4, Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, false));
    }

    /**
     * Border-aligned crenellated stone-brick citadel curtain walls with corner bastion watchtowers.
     */
    private static void paintCitadelWall(
            Map<IntPos, BlockState> out, WfcTownGrid grid, int gx, int gz, int ox, int by, int oz) {
        fillFloor(out, ox, by, oz, Blocks.STONE_BRICKS.defaultBlockState());
        boolean northEdge = gz == 0;
        boolean southEdge = gz == grid.depth() - 1;
        boolean westEdge = gx == 0;
        boolean eastEdge = gx == grid.width() - 1;
        boolean isCorner = (northEdge || southEdge) && (westEdge || eastEdge);

        if (isCorner) {
            // 5x5 Fortified Stone Bastion Tower (y=1..6)
            for (int y = 1; y <= 6; y++) {
                for (int lx = 0; lx < 5; lx++) {
                    for (int lz = 0; lz < 5; lz++) {
                        boolean border = lx == 0 || lx == 4 || lz == 0 || lz == 4;
                        if (!border) {
                            if (y == 6) {
                                put(out, ox, by, oz, lx, y, lz, Blocks.STONE_BRICKS.defaultBlockState());
                            }
                            continue;
                        }
                        boolean corner = (lx == 0 || lx == 4) && (lz == 0 || lz == 4);
                        if (corner) {
                            put(out, ox, by, oz, lx, y, lz, Blocks.CHISELED_STONE_BRICKS.defaultBlockState());
                        } else if (y == 4 && (lx == 2 || lz == 2)) {
                            put(out, ox, by, oz, lx, y, lz, Blocks.IRON_BARS.defaultBlockState());
                        } else {
                            put(out, ox, by, oz, lx, y, lz, Blocks.STONE_BRICKS.defaultBlockState());
                        }
                    }
                }
            }
            for (int i = 0; i < 5; i += 2) {
                put(out, ox, by, oz, i, 7, 0, Blocks.STONE_BRICK_WALL.defaultBlockState());
                put(out, ox, by, oz, i, 7, 4, Blocks.STONE_BRICK_WALL.defaultBlockState());
                put(out, ox, by, oz, 0, 7, i, Blocks.STONE_BRICK_WALL.defaultBlockState());
                put(out, ox, by, oz, 4, 7, i, Blocks.STONE_BRICK_WALL.defaultBlockState());
            }
            put(out, ox, by, oz, 2, 7, 2, Blocks.CAMPFIRE.defaultBlockState().setValue(CampfireBlock.LIT, true));
            return;
        }

        if (northEdge || southEdge) {
            // East–West curtain wall with battlement walkway & crenellations
            for (int y = 1; y <= 4; y++) {
                for (int lx = 0; lx < 5; lx++) {
                    for (int lz = 1; lz <= 3; lz++) {
                        put(out, ox, by, oz, lx, y, lz,
                                (y == 4 && lx == 2 && lz == 2)
                                        ? Blocks.CHISELED_STONE_BRICKS.defaultBlockState()
                                        : Blocks.STONE_BRICKS.defaultBlockState());
                    }
                }
            }
            for (int lx = 0; lx < 5; lx += 2) {
                put(out, ox, by, oz, lx, 5, 1, Blocks.STONE_BRICK_WALL.defaultBlockState());
                put(out, ox, by, oz, lx, 5, 3, Blocks.STONE_BRICK_WALL.defaultBlockState());
            }
            put(out, ox, by, oz, 2, 5, 2, Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, false));
        } else {
            // North–South curtain wall with battlement walkway & crenellations
            for (int y = 1; y <= 4; y++) {
                for (int lz = 0; lz < 5; lz++) {
                    for (int lx = 1; lx <= 3; lx++) {
                        put(out, ox, by, oz, lx, y, lz,
                                (y == 4 && lx == 2 && lz == 2)
                                        ? Blocks.CHISELED_STONE_BRICKS.defaultBlockState()
                                        : Blocks.STONE_BRICKS.defaultBlockState());
                    }
                }
            }
            for (int lz = 0; lz < 5; lz += 2) {
                put(out, ox, by, oz, 1, 5, lz, Blocks.STONE_BRICK_WALL.defaultBlockState());
                put(out, ox, by, oz, 3, 5, lz, Blocks.STONE_BRICK_WALL.defaultBlockState());
            }
            put(out, ox, by, oz, 2, 5, 2, Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, false));
        }
    }

    /**
     * Arched timber or stone-brick bridge oriented along neighboring road corridors over rivers.
     */
    private static void paintBridge(
            Map<IntPos, BlockState> out, WfcTownGrid grid, int gx, int gz, int ox, int by, int oz, boolean stone) {
        boolean connectEW = isRoadAt(grid, gx - 1, gz) || isRoadAt(grid, gx + 1, gz);
        boolean connectNS = isRoadAt(grid, gx, gz - 1) || isRoadAt(grid, gx, gz + 1);
        if (!connectEW && !connectNS) {
            connectNS = true;
        }
        BlockState deck = stone ? Blocks.STONE_BRICKS.defaultBlockState() : Blocks.OAK_PLANKS.defaultBlockState();
        BlockState trim = stone ? Blocks.CHISELED_STONE_BRICKS.defaultBlockState() : Blocks.OAK_LOG.defaultBlockState();
        BlockState rail = stone ? Blocks.STONE_BRICK_WALL.defaultBlockState() : Blocks.OAK_FENCE.defaultBlockState();

        // Corner bridge piers extending downward into the riverbed (y = -4..0)
        for (int y = -4; y <= 0; y++) {
            put(out, ox, by, oz, 0, y, 0, trim);
            put(out, ox, by, oz, 4, y, 0, trim);
            put(out, ox, by, oz, 0, y, 4, trim);
            put(out, ox, by, oz, 4, y, 4, trim);
        }

        if (connectNS && !connectEW) {
            for (int lz = 0; lz < 5; lz++) {
                for (int lx = 1; lx <= 3; lx++) {
                    put(out, ox, by, oz, lx, 0, lz, deck);
                }
                put(out, ox, by, oz, 0, 0, lz, trim);
                put(out, ox, by, oz, 4, 0, lz, trim);
                put(out, ox, by, oz, 0, 1, lz, rail);
                put(out, ox, by, oz, 4, 1, lz, rail);
            }
            put(out, ox, by, oz, 0, 2, 2, Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, false));
            put(out, ox, by, oz, 4, 2, 2, Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, false));
        } else if (connectEW && !connectNS) {
            for (int lx = 0; lx < 5; lx++) {
                for (int lz = 1; lz <= 3; lz++) {
                    put(out, ox, by, oz, lx, 0, lz, deck);
                }
                put(out, ox, by, oz, lx, 0, 0, trim);
                put(out, ox, by, oz, lx, 0, 4, trim);
                put(out, ox, by, oz, lx, 1, 0, rail);
                put(out, ox, by, oz, lx, 1, 4, rail);
            }
            put(out, ox, by, oz, 2, 2, 0, Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, false));
            put(out, ox, by, oz, 2, 2, 4, Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, false));
        } else {
            // 4-way arched bridge junction over water
            fillFloor(out, ox, by, oz, deck);
            put(out, ox, by, oz, 0, 1, 0, rail);
            put(out, ox, by, oz, 4, 1, 0, rail);
            put(out, ox, by, oz, 0, 1, 4, rail);
            put(out, ox, by, oz, 4, 1, 4, rail);
            put(out, ox, by, oz, 0, 2, 0, Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, false));
            put(out, ox, by, oz, 4, 2, 4, Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, false));
        }
    }

    /**
     * Wooden riverside quay & mooring pier resting on pilings over open water (never fills in rivers).
     */
    private static void paintRiversideDock(Map<IntPos, BlockState> out, int ox, int by, int oz) {
        // Corner pilings reaching down into riverbed
        for (int y = -4; y <= 0; y++) {
            put(out, ox, by, oz, 0, y, 0, Blocks.OAK_LOG.defaultBlockState());
            put(out, ox, by, oz, 4, y, 0, Blocks.OAK_LOG.defaultBlockState());
            put(out, ox, by, oz, 0, y, 4, Blocks.OAK_LOG.defaultBlockState());
            put(out, ox, by, oz, 4, y, 4, Blocks.OAK_LOG.defaultBlockState());
        }
        // Timber pier deck above water surface
        for (int lx = 1; lx <= 3; lx++) {
            for (int lz = 0; lz < 5; lz++) {
                put(out, ox, by, oz, lx, 0, lz, Blocks.SPRUCE_PLANKS.defaultBlockState());
            }
        }
        put(out, ox, by, oz, 1, 1, 0, Blocks.OAK_FENCE.defaultBlockState());
        put(out, ox, by, oz, 3, 1, 0, Blocks.OAK_FENCE.defaultBlockState());
        put(out, ox, by, oz, 1, 2, 0, Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, false));
        put(out, ox, by, oz, 3, 1, 3, Blocks.HAY_BLOCK.defaultBlockState());
        put(out, ox, by, oz, 2, 1, 4, Blocks.CHEST.defaultBlockState());
    }

    private static boolean isRoadAt(WfcTownGrid grid, int gx, int gz) {
        if (gx < 0 || gx >= grid.width() || gz < 0 || gz >= grid.depth()) {
            return false;
        }
        return grid.moduleAt(gx, gz).isRoad();
    }

    /**
     * Pitched North–South roof with closed solid gable end-walls at {@code lz = 0} and {@code lz = 4}.
     */
    private static void paintGabledRoof(
            Map<IntPos, BlockState> out,
            int ox,
            int by,
            int oz,
            int startY,
            Block stairBlock,
            BlockState ridgeBlock,
            BlockState gableWall
    ) {
        BlockState eastFacing = stairBlock.defaultBlockState().setValue(StairBlock.FACING, Direction.EAST);
        BlockState westFacing = stairBlock.defaultBlockState().setValue(StairBlock.FACING, Direction.WEST);
        for (int lz = 0; lz < 5; lz++) {
            put(out, ox, by, oz, 0, startY, lz, eastFacing);
            put(out, ox, by, oz, 4, startY, lz, westFacing);
            put(out, ox, by, oz, 1, startY + 1, lz, eastFacing);
            put(out, ox, by, oz, 3, startY + 1, lz, westFacing);
            put(out, ox, by, oz, 2, startY + 2, lz, ridgeBlock);
        }
        // Closed gable triangles at front (lz=0) and back (lz=4)
        for (int lz : new int[]{0, 4}) {
            put(out, ox, by, oz, 1, startY, lz, gableWall);
            put(out, ox, by, oz, 2, startY, lz, gableWall);
            put(out, ox, by, oz, 3, startY, lz, gableWall);
            put(out, ox, by, oz, 2, startY + 1, lz, gableWall);
        }
    }

    /**
     * Pitched East–West roof with closed solid gable end-walls at {@code lx = 0} and {@code lx = 4}.
     */
    private static void paintEastWestGabledRoof(
            Map<IntPos, BlockState> out,
            int ox,
            int by,
            int oz,
            int startY,
            Block stairBlock,
            BlockState ridgeBlock,
            BlockState gableWall
    ) {
        BlockState southFacing = stairBlock.defaultBlockState().setValue(StairBlock.FACING, Direction.SOUTH);
        BlockState northFacing = stairBlock.defaultBlockState().setValue(StairBlock.FACING, Direction.NORTH);
        for (int lx = 0; lx < 5; lx++) {
            put(out, ox, by, oz, lx, startY, 0, southFacing);
            put(out, ox, by, oz, lx, startY, 4, northFacing);
            put(out, ox, by, oz, lx, startY + 1, 1, southFacing);
            put(out, ox, by, oz, lx, startY + 1, 3, northFacing);
            put(out, ox, by, oz, lx, startY + 2, 2, ridgeBlock);
        }
        for (int lx : new int[]{0, 4}) {
            put(out, ox, by, oz, lx, startY, 1, gableWall);
            put(out, ox, by, oz, lx, startY, 2, gableWall);
            put(out, ox, by, oz, lx, startY, 3, gableWall);
            put(out, ox, by, oz, lx, startY + 1, 2, gableWall);
        }
    }
}
