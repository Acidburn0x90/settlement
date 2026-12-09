package com.settlement.mc.persistence;

import com.settlement.sim.core.SimulationConstants;
import com.settlement.sim.core.town.Settlement;
import com.settlement.sim.core.world.OffscreenCatchUp;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.event.level.ChunkEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/**
 * Applies elapsed-time economic shift progression on overworld chunk load and server tick.
 * <p>
 * Returns immediately in O(1) whenever fewer than {@link SimulationConstants#TICKS_PER_SHIFT}
 * ticks have elapsed since {@code lastSimulatedTick}, avoiding chunk-load I/O storms and
 * preserving sub-shift elapsed tick remainders.
 */
public final class ChunkCatchUp {

    private ChunkCatchUp() {
    }

    /**
     * NeoForge chunk-load listener entry point.
     *
     * @param event chunk load event
     */
    public static void onChunkLoad(ChunkEvent.Load event) {
        if (event.getLevel() instanceof ServerLevel serverLevel
                && serverLevel.dimension() == Level.OVERWORLD) {
            advanceIfDue(serverLevel);
        }
    }

    /**
     * NeoForge server-tick listener ensuring loaded settlements advance every shift even without
     * chunk-load events.
     *
     * @param event post-tick event
     */
    public static void onServerTick(ServerTickEvent.Post event) {
        ServerLevel overworld = event.getServer().overworld();
        if (overworld != null) {
            advanceIfDue(overworld);
        }
    }

    private static void advanceIfDue(ServerLevel serverLevel) {
        WorldLedgerSavedData ledger = WorldLedgerSavedData.getOrCreate(serverLevel.getServer());
        long lastTick = ledger.getLastSimulatedTick();
        long now = serverLevel.getGameTime();
        if (now - lastTick < SimulationConstants.TICKS_PER_SHIFT) {
            return;
        }
        if (ledger.getSettlements().isEmpty()) {
            ledger.setLastSimulatedTick(now);
            return;
        }

        OffscreenCatchUp.Plan plan = OffscreenCatchUp.plan(
                lastTick,
                now,
                SimulationConstants.TICKS_PER_SHIFT,
                SimulationConstants.MAX_CATCHUP_SHIFTS
        );
        if (plan.simulatedShifts() > 0L) {
            for (Settlement settlement : ledger.getSettlements().values()) {
                settlement.catchUpShifts(plan.simulatedShifts());
            }
            ledger.setLastSimulatedTick(
                    OffscreenCatchUp.nextWatermark(lastTick, now, plan, SimulationConstants.TICKS_PER_SHIFT)
            );
            ledger.markUpdated();
        }
    }
}
