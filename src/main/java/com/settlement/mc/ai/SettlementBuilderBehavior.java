package com.settlement.mc.ai;

import com.settlement.mc.adapter.BlockBuildExecutor;
import com.settlement.sim.core.IntPos;
import com.settlement.sim.core.agent.StuckWatchdog;
import com.settlement.sim.core.town.BuildPlanner;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.ai.behavior.Behavior;
import net.minecraft.world.entity.ai.memory.MemoryStatus;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Safe physical builder {@link Behavior} for settlement citizens.
 * <p>
 * The builder walks to its assigned target, clears any liquid/foliage in a small work volume,
 * places a solid block bottom-up, and aborts with a {@link StuckWatchdog} reset if it stops
 * making progress.
 */
public final class SettlementBuilderBehavior extends Behavior<Villager> {

    /** Distance in blocks at which the builder can reach its target. */
    public static final double BUILD_REACH = 3.0;

    /** Ticks without movement before the builder aborts. */
    public static final int STUCK_TIMEOUT_TICKS = 200;

    /** Minimum ticks between repath attempts on unreachable build targets. */
    public static final int REPATH_COOLDOWN_TICKS = 20;

    /** Half-width of the clear volume around the target. */
    public static final int CLEAR_RADIUS = 1;

    private final StuckWatchdog watchdog = new StuckWatchdog(STUCK_TIMEOUT_TICKS, 0L, new IntPos(0, 0, 0));
    private long nextRepathTick;

    /**
     * Creates the builder behavior requiring settlement citizenship and an assigned build target.
     */
    public SettlementBuilderBehavior() {
        super(
                Map.of(
                        SettlementMemories.SETTLEMENT_CITIZEN.get(), MemoryStatus.VALUE_PRESENT,
                        SettlementMemories.SETTLEMENT_BUILD_TARGET.get(), MemoryStatus.VALUE_PRESENT
                ),
                STUCK_TIMEOUT_TICKS + 60
        );
    }

    @Override
    protected boolean checkExtraStartConditions(ServerLevel level, Villager villager) {
        return villager.getBrain().isMemoryValue(SettlementMemories.SETTLEMENT_CITIZEN.get(), true)
                && villager.getBrain().hasMemoryValue(SettlementMemories.SETTLEMENT_BUILD_TARGET.get());
    }

    @Override
    protected boolean canStillUse(ServerLevel level, Villager villager, long gameTime) {
        return this.checkExtraStartConditions(level, villager);
    }

    @Override
    protected void start(ServerLevel level, Villager villager, long gameTime) {
        BlockPos current = villager.blockPosition();
        this.watchdog.recordProgress(gameTime, new IntPos(current.getX(), current.getY(), current.getZ()));
        this.nextRepathTick = gameTime + REPATH_COOLDOWN_TICKS;
        this.walkToTarget(villager);
    }

    @Override
    protected void tick(ServerLevel level, Villager villager, long gameTime) {
        BlockPos current = villager.blockPosition();
        if (this.watchdog.update(gameTime, new IntPos(current.getX(), current.getY(), current.getZ()))
                == StuckWatchdog.State.STUCK) {
            villager.getNavigation().stop();
            villager.getBrain().eraseMemory(SettlementMemories.SETTLEMENT_BUILD_TARGET.get());
            return;
        }

        Optional<BlockPos> target = villager.getBrain().getMemory(SettlementMemories.SETTLEMENT_BUILD_TARGET.get());
        if (target.isEmpty()) {
            return;
        }
        if (current.distSqr(target.get()) > BUILD_REACH * BUILD_REACH) {
            if (villager.getNavigation().isDone() && gameTime >= this.nextRepathTick) {
                this.nextRepathTick = gameTime + REPATH_COOLDOWN_TICKS;
                this.walkToTarget(villager);
            }
            return;
        }

        this.build(level, target.get());
        villager.getBrain().eraseMemory(SettlementMemories.SETTLEMENT_BUILD_TARGET.get());
    }

    private void build(ServerLevel level, BlockPos target) {
        List<IntPos> placements = List.of(new IntPos(target.getX(), target.getY(), target.getZ()));
        List<IntPos> liquids = new ArrayList<>();
        List<IntPos> foliage = new ArrayList<>();

        for (BlockPos pos : BlockPos.betweenClosed(
                target.offset(-CLEAR_RADIUS, -CLEAR_RADIUS, -CLEAR_RADIUS),
                target.offset(CLEAR_RADIUS, CLEAR_RADIUS, CLEAR_RADIUS))) {
            if (!level.isInWorldBounds(pos)
                    || !level.getChunkSource().hasChunk(
                            SectionPos.blockToSectionCoord(pos.getX()),
                            SectionPos.blockToSectionCoord(pos.getZ()))) {
                continue;
            }
            BlockState state = level.getBlockState(pos);
            IntPos key = new IntPos(pos.getX(), pos.getY(), pos.getZ());
            if (!state.getFluidState().isEmpty()) {
                liquids.add(key);
            } else if (isClearableFoliage(state)) {
                foliage.add(key);
            }
        }

        BuildPlanner.BuildPlan plan = BuildPlanner.plan(placements, liquids, foliage);
        BlockBuildExecutor.executeAll(level, plan, Blocks.COBBLESTONE.defaultBlockState());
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

    private void walkToTarget(Villager villager) {
        villager.getBrain().getMemory(SettlementMemories.SETTLEMENT_BUILD_TARGET.get()).ifPresent(target ->
                villager.getNavigation().moveTo(target.getX() + 0.5, target.getY(), target.getZ() + 0.5, 0.5));
    }
}
