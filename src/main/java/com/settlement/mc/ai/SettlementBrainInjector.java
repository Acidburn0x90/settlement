package com.settlement.mc.ai;

import com.google.common.collect.ImmutableList;
import com.mojang.datafixers.util.Pair;
import com.settlement.sim.core.agent.TaskBoard;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.ai.Brain;
import net.minecraft.world.entity.ai.behavior.BehaviorControl;
import net.minecraft.world.entity.ai.memory.MemoryStatus;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.npc.villager.VillagerProfession;
import net.minecraft.world.entity.schedule.Activity;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.level.LevelEvent;

import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Injects settlement citizen behaviors into vanilla {@link Villager} brains without altering
 * vanilla schedules or non-citizen villagers.
 * <p>
 * Behaviors are attached idempotently to {@link Activity#CORE} so schedule transitions never evict
 * them, while remaining strictly dormant unless {@link SettlementMemories#SETTLEMENT_CITIZEN} is
 * {@code true}. Persistent citizenship is restored from
 * {@link SettlementMemories#CITIZEN_ATTACHMENT} on reload without allocating attachments on
 * ordinary vanilla villagers.
 */
public final class SettlementBrainInjector {

    /** Per-server-level atomic target reservation boards, cleared on level unload. */
    private static final Map<ServerLevel, TaskBoard> TASK_BOARDS = new ConcurrentHashMap<>();

    private SettlementBrainInjector() {
    }

    /**
     * Returns the shared {@link TaskBoard} for {@code level}, creating one lazily if absent.
     *
     * @param level authoritative server level
     * @return level-scoped atomic reservation board
     * @throws IllegalArgumentException if {@code level} is {@code null}
     */
    public static TaskBoard taskBoard(ServerLevel level) {
        if (level == null) {
            throw new IllegalArgumentException("level must not be null");
        }
        return TASK_BOARDS.computeIfAbsent(level, ignored -> new TaskBoard());
    }

    /**
     * Idempotently registers settlement memory slots and citizen-gated behaviors on a server-side
     * villager's brain, then syncs persistent citizenship and profession state.
     *
     * @param villager target villager
     */
    public static void inject(Villager villager) {
        if (villager == null || villager.level().isClientSide()) {
            return;
        }
        Brain<Villager> brain = villager.getBrain();
        // Guard against duplicate behavior insertion when inject() is called multiple times.
        if (!brain.checkMemory(SettlementMemories.SETTLEMENT_CITIZEN.get(), MemoryStatus.REGISTERED)) {
            brain.addActivity(
                    Activity.CORE,
                    ImmutableList.<Pair<Integer, ? extends BehaviorControl<? super Villager>>>of(
                            Pair.of(0, new SettlementWorkBehavior()),
                            Pair.of(1, new SettlementUtilityBehavior()),
                            Pair.of(2, new SettlementBuilderBehavior())),
                    Set.of(),
                    Set.of()
            );
        }

        // Read existing attachment without allocating default data on untouched vanilla villagers.
        boolean persistedCitizen = villager.getExistingData(SettlementMemories.CITIZEN_ATTACHMENT)
                .orElse(Boolean.FALSE);
        if (persistedCitizen && !brain.isMemoryValue(SettlementMemories.SETTLEMENT_CITIZEN.get(), true)) {
            brain.setMemory(SettlementMemories.SETTLEMENT_CITIZEN.get(), true);
        }

        if (brain.isMemoryValue(SettlementMemories.SETTLEMENT_CITIZEN.get(), true)) {
            if (!persistedCitizen) {
                villager.setData(SettlementMemories.CITIZEN_ATTACHMENT, true);
            }
            if (villager.getVillagerData().profession().is(VillagerProfession.NONE)) {
                SettlementProfessions.assignGranaryKeeper(villager);
            }
        }
    }

    /**
     * NeoForge extension point: injects settlement behaviors when a villager joins a server level.
     *
     * @param event entity join event
     */
    public static void onEntityJoin(EntityJoinLevelEvent event) {
        if (!event.getLevel().isClientSide() && event.getEntity() instanceof Villager villager) {
            inject(villager);
        }
    }

    /**
     * Releases level-scoped task reservations when a server level unloads.
     *
     * @param event level unload event
     */
    public static void onLevelUnload(LevelEvent.Unload event) {
        if (event.getLevel() instanceof ServerLevel serverLevel) {
            TASK_BOARDS.remove(serverLevel);
        }
    }
}
