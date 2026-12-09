package com.settlement.mc.ai;

import com.settlement.sim.core.IntPos;
import com.settlement.sim.core.SimulationConstants;
import com.settlement.sim.core.agent.TaskBoard;
import com.settlement.sim.core.agent.UtilityAction;
import com.settlement.sim.core.agent.UtilityContext;
import com.settlement.sim.core.agent.UtilityScorer;
import com.settlement.sim.core.world.Season;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.ai.behavior.Behavior;
import net.minecraft.world.entity.ai.memory.MemoryStatus;
import net.minecraft.world.entity.ai.village.poi.PoiManager;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.state.BlockState;

import java.util.Map;
import java.util.Optional;

/**
 * Connects the pure {@link UtilityScorer} to a settlement citizen's brain.
 * <p>
 * Staggered by entity ID across {@value #EVALUATION_INTERVAL} ticks so villagers never create
 * thundering-herd CPU spikes, skips crop scans during emergency hunger or {@link Season#WINTER},
 * and atomically reserves chosen targets on the level's {@link TaskBoard}.
 */
public final class SettlementUtilityBehavior extends Behavior<Villager> {

    /** Ticks between utility evaluations per villager. */
    public static final int EVALUATION_INTERVAL = 100;

    /** Radius in blocks searched for ripe crops. */
    public static final int CROP_SCAN_RADIUS = 8;

    /** Radius in blocks searched for a granary POI. */
    public static final int GRANARY_SCAN_RADIUS = 32;

    /**
     * Creates the utility behavior requiring settlement citizenship and registering task memories.
     */
    public SettlementUtilityBehavior() {
        super(
                Map.of(
                        SettlementMemories.SETTLEMENT_CITIZEN.get(), MemoryStatus.VALUE_PRESENT,
                        SettlementMemories.SETTLEMENT_TASK_TARGET.get(), MemoryStatus.REGISTERED,
                        SettlementMemories.SETTLEMENT_BUILD_TARGET.get(), MemoryStatus.REGISTERED
                ),
                1,
                1
        );
    }

    @Override
    protected boolean checkExtraStartConditions(ServerLevel level, Villager villager) {
        long phase = Math.floorMod((long) villager.getId(), EVALUATION_INTERVAL);
        return Math.floorMod(level.getGameTime() + phase, EVALUATION_INTERVAL) == 0L
                && villager.getBrain().isMemoryValue(SettlementMemories.SETTLEMENT_CITIZEN.get(), true)
                && !villager.getBrain().hasMemoryValue(SettlementMemories.SETTLEMENT_TASK_TARGET.get());
    }

    @Override
    protected boolean canStillUse(ServerLevel level, Villager villager, long gameTime) {
        return false;
    }

    @Override
    protected void start(ServerLevel level, Villager villager, long gameTime) {
        boolean hungry = villager.wantsMoreFood();
        boolean carryingHarvest = villager.hasExcessFood();
        Season season = seasonAt(level.getGameTime());
        BlockPos origin = villager.blockPosition();
        TaskBoard taskBoard = SettlementBrainInjector.taskBoard(level);

        // Skip the 17x5x17 crop scan when emergency eating dominates or crops yield 0 in winter.
        Optional<BlockPos> ripeCrop = (hungry || season == Season.WINTER)
                ? Optional.empty()
                : this.findRipeCrop(level, origin, taskBoard);

        UtilityContext context = new UtilityContext(
                hungry ? 4 : UtilityContext.MAX_HUNGER,
                hungry ? 1 : 0,
                ripeCrop.isPresent() ? 8 : 0,
                carryingHarvest ? 100L : 0L,
                100L,
                carryingHarvest ? 16L : 0L,
                season
        );

        Optional<UtilityAction> action = UtilityScorer.choose(context);
        if (action.isEmpty()) {
            return;
        }
        switch (action.orElseThrow()) {
            case EAT -> villager.eatAndDigestFood();
            case TEND_CROP -> ripeCrop.ifPresent(pos -> {
                if (taskBoard.tryReserve(new IntPos(pos.getX(), pos.getY(), pos.getZ()), villager.getUUID())) {
                    villager.getBrain().setMemory(SettlementMemories.SETTLEMENT_TASK_TARGET.get(), pos);
                }
            });
            case STORE_HARVEST -> this.findGranary(level, origin).ifPresent(pos -> {
                if (taskBoard.tryReserve(new IntPos(pos.getX(), pos.getY(), pos.getZ()), villager.getUUID())) {
                    villager.getBrain().setMemory(SettlementMemories.SETTLEMENT_TASK_TARGET.get(), pos);
                }
            });
        }
    }

    private Optional<BlockPos> findRipeCrop(ServerLevel level, BlockPos origin, TaskBoard taskBoard) {
        BlockPos best = null;
        double bestDistSqr = Double.POSITIVE_INFINITY;
        for (BlockPos pos : BlockPos.betweenClosed(
                origin.offset(-CROP_SCAN_RADIUS, -2, -CROP_SCAN_RADIUS),
                origin.offset(CROP_SCAN_RADIUS, 2, CROP_SCAN_RADIUS))) {
            if (!level.isInWorldBounds(pos)
                    || !level.getChunkSource().hasChunk(
                            SectionPos.blockToSectionCoord(pos.getX()),
                            SectionPos.blockToSectionCoord(pos.getZ()))) {
                continue;
            }
            BlockState state = level.getBlockState(pos);
            if (state.getBlock() instanceof CropBlock crop && crop.isMaxAge(state)) {
                double distSqr = pos.distSqr(origin);
                if (distSqr < bestDistSqr
                        && !taskBoard.isReserved(new IntPos(pos.getX(), pos.getY(), pos.getZ()))) {
                    best = pos.immutable();
                    bestDistSqr = distSqr;
                    if (distSqr <= 4.0) {
                        return Optional.of(best);
                    }
                }
            }
        }
        return Optional.ofNullable(best);
    }

    private Optional<BlockPos> findGranary(ServerLevel level, BlockPos origin) {
        return level.getPoiManager().findClosest(
                holder -> holder.is(SettlementPoiTypes.GRANARY.getKey()),
                origin,
                GRANARY_SCAN_RADIUS,
                PoiManager.Occupancy.ANY
        );
    }

    private static Season seasonAt(long gameTime) {
        long ticksPerDay = (long) SimulationConstants.SHIFTS_PER_DAY * SimulationConstants.TICKS_PER_SHIFT;
        long day = Math.floorMod(Math.floorDiv(gameTime, ticksPerDay), SimulationConstants.DAYS_PER_YEAR);
        return Season.values()[(int) (day / SimulationConstants.DAYS_PER_SEASON)];
    }
}
