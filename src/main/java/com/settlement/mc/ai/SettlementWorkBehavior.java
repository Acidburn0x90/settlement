package com.settlement.mc.ai;

import com.settlement.sim.core.IntPos;
import com.settlement.sim.core.agent.StuckWatchdog;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.ai.behavior.Behavior;
import net.minecraft.world.entity.ai.memory.MemoryStatus;
import net.minecraft.world.entity.npc.villager.Villager;

import java.util.Map;
import java.util.Optional;

/**
 * Citizen work navigation {@link Behavior} with {@link StuckWatchdog} protection, repath
 * cooldown, and automatic {@code TaskBoard} target release on arrival, timeout, or stop.
 * <p>
 * The behavior only runs while {@link SettlementMemories#SETTLEMENT_CITIZEN} is present, so
 * ordinary vanilla villagers are never affected.
 */
public final class SettlementWorkBehavior extends Behavior<Villager> {

    /** Distance in blocks at which a task target counts as reached. */
    public static final double ARRIVAL_DISTANCE = 2.0;

    /** Movement speed modifier used while walking to a task target. */
    public static final double WALK_SPEED = 0.5;

    /** Ticks without spatial progress before abandoning the task target. */
    public static final int STUCK_TIMEOUT_TICKS = 200;

    /** Minimum ticks between repath attempts on unreachable targets. */
    public static final int REPATH_COOLDOWN_TICKS = 20;

    private final StuckWatchdog watchdog = new StuckWatchdog(STUCK_TIMEOUT_TICKS, 0L, new IntPos(0, 0, 0));
    private long nextRepathTick;

    /**
     * Creates the behavior requiring settlement citizenship and an assigned task target.
     */
    public SettlementWorkBehavior() {
        super(
                Map.of(
                        SettlementMemories.SETTLEMENT_CITIZEN.get(), MemoryStatus.VALUE_PRESENT,
                        SettlementMemories.SETTLEMENT_TASK_TARGET.get(), MemoryStatus.VALUE_PRESENT
                ),
                STUCK_TIMEOUT_TICKS + 60
        );
    }

    @Override
    protected boolean checkExtraStartConditions(ServerLevel level, Villager villager) {
        return villager.getBrain().isMemoryValue(SettlementMemories.SETTLEMENT_CITIZEN.get(), true)
                && villager.getBrain().hasMemoryValue(SettlementMemories.SETTLEMENT_TASK_TARGET.get());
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
            SettlementBrainInjector.taskBoard(level).releaseAll(villager.getUUID());
            villager.getBrain().eraseMemory(SettlementMemories.SETTLEMENT_TASK_TARGET.get());
            return;
        }

        Optional<BlockPos> target = villager.getBrain().getMemory(SettlementMemories.SETTLEMENT_TASK_TARGET.get());
        if (target.isEmpty()) {
            return;
        }
        BlockPos targetPos = target.get();
        if (current.distSqr(targetPos) <= ARRIVAL_DISTANCE * ARRIVAL_DISTANCE) {
            SettlementBrainInjector.taskBoard(level).release(
                    new IntPos(targetPos.getX(), targetPos.getY(), targetPos.getZ()),
                    villager.getUUID()
            );
            villager.getBrain().eraseMemory(SettlementMemories.SETTLEMENT_TASK_TARGET.get());
            return;
        }
        if (villager.getNavigation().isDone() && gameTime >= this.nextRepathTick) {
            this.nextRepathTick = gameTime + REPATH_COOLDOWN_TICKS;
            this.walkToTarget(villager);
        }
    }

    @Override
    protected void stop(ServerLevel level, Villager villager, long gameTime) {
        SettlementBrainInjector.taskBoard(level).releaseAll(villager.getUUID());
    }

    private void walkToTarget(Villager villager) {
        villager.getBrain().getMemory(SettlementMemories.SETTLEMENT_TASK_TARGET.get()).ifPresent(target ->
                villager.getNavigation().moveTo(target.getX() + 0.5, target.getY(), target.getZ() + 0.5, WALK_SPEED));
    }
}
