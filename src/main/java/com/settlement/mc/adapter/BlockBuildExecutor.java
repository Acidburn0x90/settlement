package com.settlement.mc.adapter;

import com.settlement.sim.core.town.BuildAction;
import com.settlement.sim.core.town.BuildPlanner;
import com.settlement.sim.core.town.BuildStep;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

import java.util.List;

/**
 * Executes an ordered {@link BuildPlanner.BuildPlan} against an authoritative
 * {@link ServerLevel}, clearing liquids and foliage before placement while protecting
 * unbreakable blocks.
 */
public final class BlockBuildExecutor {

    private BlockBuildExecutor() {
    }

    /**
     * Executes one construction step.
     *
     * @param level     authoritative server level
     * @param step      ordered build step
     * @param placement solid state to place for {@link BuildAction#PLACE}
     * @return {@code true} when the world changed or the clear/placement was already satisfied
     */
    public static boolean execute(ServerLevel level, BuildStep step, BlockState placement) {
        if (level == null || step == null || placement == null) {
            throw new IllegalArgumentException("level, step, and placement must not be null");
        }
        BlockPos pos = new BlockPos(step.pos().x(), step.pos().y(), step.pos().z());
        return executeAt(level, pos, step.action(), placement);
    }

    /**
     * Executes an entire ordered plan using a single reusable {@link BlockPos.MutableBlockPos}.
     *
     * @param level     authoritative server level
     * @param plan      ordered plan
     * @param placement solid state to place
     * @return number of successful steps
     */
    public static int executeAll(ServerLevel level, BuildPlanner.BuildPlan plan, BlockState placement) {
        if (level == null || plan == null || placement == null) {
            throw new IllegalArgumentException("level, plan, and placement must not be null");
        }
        int completed = 0;
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        List<BuildStep> steps = plan.steps();
        for (int i = 0, n = steps.size(); i < n; i++) {
            BuildStep step = steps.get(i);
            cursor.set(step.pos().x(), step.pos().y(), step.pos().z());
            if (executeAt(level, cursor, step.action(), placement)) {
                completed++;
            }
        }
        return completed;
    }

    private static boolean executeAt(ServerLevel level, BlockPos pos, BuildAction action, BlockState placement) {
        if (!level.isInWorldBounds(pos)
                || !level.getChunkSource().hasChunk(
                        SectionPos.blockToSectionCoord(pos.getX()),
                        SectionPos.blockToSectionCoord(pos.getZ()))) {
            return false;
        }
        BlockState current = level.getBlockState(pos);
        return switch (action) {
            case CLEAR_LIQUID -> current.getFluidState().isEmpty()
                    || level.setBlock(pos, Blocks.AIR.defaultBlockState(), 3);
            case CLEAR_FOLIAGE -> !isClearableFoliage(current)
                    || level.setBlock(pos, Blocks.AIR.defaultBlockState(), 3);
            case PLACE -> {
                if (current.equals(placement)) {
                    yield true;
                }
                if (current.getDestroySpeed(level, pos) < 0.0F) {
                    yield false;
                }
                yield level.setBlock(pos, placement, 3);
            }
        };
    }

    private static boolean isClearableFoliage(BlockState state) {
        return !state.isAir()
                && state.getFluidState().isEmpty()
                && (state.is(BlockTags.LEAVES)
                || state.is(BlockTags.LOGS)
                || state.is(BlockTags.REPLACEABLE)
                || state.is(BlockTags.FLOWERS)
                || state.is(BlockTags.SAPLINGS)
                || state.is(BlockTags.SNOW));
    }
}
