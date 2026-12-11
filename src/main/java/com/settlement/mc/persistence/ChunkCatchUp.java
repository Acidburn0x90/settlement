package com.settlement.mc.persistence;

import com.settlement.mc.adapter.SettlementLifecycleService;
import com.settlement.sim.core.SimulationConstants;
import com.settlement.sim.core.town.Settlement;
import com.settlement.sim.core.town.SettlementSite;
import com.settlement.sim.core.world.OffscreenCatchUp;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.event.level.ChunkEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import java.util.ArrayList;
import java.util.List;

/**
 * Applies elapsed-time economic shift progression on overworld chunk load and server tick,
 * automatically triggering physical concentric WFC evolution whenever a settlement's population
 * crosses into a higher {@link com.settlement.sim.core.town.SettlementStage}.
 * <p>
 * Returns immediately in O(1) whenever fewer than {@link SimulationConstants#TICKS_PER_SHIFT}
 * ticks have elapsed since {@code lastSimulatedTick}. Works seamlessly with Minecraft's
 * {@code /tick rate} and {@code /tick sprint} commands.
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
     * NeoForge server-tick listener ensuring loaded settlements advance every shift and evolve
     * physically in real time as time passes or tick rate increases.
     *
     * @param event post-tick event
     */
    public static void onServerTick(ServerTickEvent.Post event) {
        ServerLevel overworld = event.getServer().overworld();
        if (overworld != null) {
            advanceIfDue(overworld);
        }
    }

    /**
     * Fast-forwards every chartered settlement by {@code shifts} economic shifts and applies
     * any unlocked physical stage evolutions immediately.
     *
     * @param serverLevel authoritative server level
     * @param shifts      number of shifts to simulate ({@code 1..MAX_CATCHUP_SHIFTS})
     * @param initiator   optional player for chat feedback
     * @return number of physical stage evolutions triggered
     */
    public static int simulateShifts(ServerLevel serverLevel, long shifts, Player initiator) {
        if (serverLevel == null || shifts <= 0L) {
            return 0;
        }
        long clamped = Math.min(shifts, SimulationConstants.MAX_CATCHUP_SHIFTS);
        WorldLedgerSavedData ledger = WorldLedgerSavedData.getOrCreate(serverLevel.getServer());
        if (ledger.getSettlements().isEmpty()) {
            return 0;
        }
        for (Settlement settlement : ledger.getSettlements().values()) {
            settlement.catchUpShifts(clamped);
        }
        ledger.markUpdated();
        return syncPhysicalStages(serverLevel, ledger, initiator);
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
            syncPhysicalStages(serverLevel, ledger, null);
        }
    }

    private static int syncPhysicalStages(
            ServerLevel serverLevel, WorldLedgerSavedData ledger, Player initiator) {
        int evolved = 0;
        List<SettlementSite> snapshot = new ArrayList<>(ledger.getSites().values());
        for (int i = 0, n = snapshot.size(); i < n; i++) {
            SettlementSite site = snapshot.get(i);
            Settlement model = ledger.getSettlements().get(site.settlementId());
            if (model == null) {
                continue;
            }
            if (model.getStage().ordinal() > site.grid().stage().ordinal()) {
                if (SettlementLifecycleService.evolveSiteToStage(
                        serverLevel, ledger, site, model.getStage(), initiator)) {
                    evolved++;
                }
            }
        }
        return evolved;
    }
}
