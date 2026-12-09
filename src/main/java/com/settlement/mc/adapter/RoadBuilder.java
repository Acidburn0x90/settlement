package com.settlement.mc.adapter;

import com.settlement.sim.core.town.PathTier;
import com.settlement.sim.core.town.RoadUpgrader;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;

import java.util.List;

/**
 * Applies planned road upgrades to an authoritative {@link ServerLevel} with flag {@code 3}.
 */
public final class RoadBuilder {

    private RoadBuilder() {
    }

    /**
     * Places all planned road cells on replaceable natural terrain surfaces without overwriting
     * fluids, structures, or crops.
     *
     * @param level authoritative server level
     * @param cells ordered road cells
     * @return number of blocks actually changed
     */
    public static int apply(ServerLevel level, List<RoadUpgrader.RoadCell> cells) {
        if (level == null || cells == null) {
            throw new IllegalArgumentException("level and cells must not be null");
        }
        int changed = 0;
        BlockPos.MutableBlockPos surfacePos = new BlockPos.MutableBlockPos();
        BlockPos.MutableBlockPos abovePos = new BlockPos.MutableBlockPos();

        for (int i = 0, n = cells.size(); i < n; i++) {
            RoadUpgrader.RoadCell cell = cells.get(i);
            BlockState state = stateFor(cell.tier());
            if (state == null) {
                continue;
            }
            int x = cell.pos().x();
            int z = cell.pos().z();
            if (!level.getChunkSource().hasChunk(
                    SectionPos.blockToSectionCoord(x), SectionPos.blockToSectionCoord(z))) {
                continue;
            }
            int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z) - 1;
            if (y < level.getMinY() || y >= level.getMaxY()) {
                continue;
            }
            surfacePos.set(x, y, z);
            BlockState surface = level.getBlockState(surfacePos);
            if (surface.equals(state) || !isNaturalRoadBase(surface)) {
                continue;
            }
            if (y + 1 < level.getMaxY()) {
                abovePos.set(x, y + 1, z);
                BlockState above = level.getBlockState(abovePos);
                if (!above.getFluidState().isEmpty()
                        || (!above.isAir() && !above.is(BlockTags.REPLACEABLE))) {
                    continue;
                }
            }
            if (level.setBlock(surfacePos, state, 3)) {
                changed++;
            }
        }
        return changed;
    }

    private static boolean isNaturalRoadBase(BlockState surface) {
        return surface.getFluidState().isEmpty()
                && (surface.is(BlockTags.DIRT)
                || surface.is(BlockTags.SAND)
                || surface.is(BlockTags.BASE_STONE_OVERWORLD)
                || surface.is(BlockTags.TERRACOTTA)
                || surface.is(Blocks.DIRT_PATH)
                || surface.is(Blocks.GRAVEL)
                || surface.is(Blocks.COBBLESTONE));
    }

    private static BlockState stateFor(PathTier tier) {
        return switch (tier) {
            case NONE -> null;
            case DIRT -> Blocks.DIRT_PATH.defaultBlockState();
            case GRAVEL -> Blocks.GRAVEL.defaultBlockState();
            case COBBLE -> Blocks.COBBLESTONE.defaultBlockState();
        };
    }
}
