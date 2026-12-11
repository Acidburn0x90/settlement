package com.settlement.mc.adapter;

import com.settlement.sim.core.IntPos;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Bounded per-tick progressive construction queue that streams large settlement builds and
 * bridge/road expansions across ticks without causing server TPS spikes, while preserving
 * atomic multi-block door/bed placement and flushing cleanly on server shutdown.
 */
public final class SettlementConstructionQueue {

    /** Maximum block placements executed per server tick per level. */
    public static final int BLOCKS_PER_TICK = 450;

    /** Jobs smaller than or equal to this threshold execute synchronously in one tick. */
    public static final int SYNC_THRESHOLD = 650;

    private static final Map<ServerLevel, Map<UUID, Deque<BlockWrite>>> QUEUES = new ConcurrentHashMap<>();

    private SettlementConstructionQueue() {
    }

    /**
     * Single block update command queued for progressive execution.
     *
     * @param pos   target world position
     * @param state target block state
     * @param flag  {@code Level#setBlock} update flag ({@code 2} for lower/foot halves, {@code 3} otherwise)
     */
    public record BlockWrite(IntPos pos, BlockState state, int flag) {}

    /**
     * Cancels any pending construction operations for {@code settlementId} in {@code level}.
     *
     * @param level        authoritative server level
     * @param settlementId owning settlement UUID
     */
    public static void cancel(ServerLevel level, UUID settlementId) {
        if (level == null || settlementId == null) {
            return;
        }
        Map<UUID, Deque<BlockWrite>> perLevel = QUEUES.get(level);
        if (perLevel != null) {
            perLevel.remove(settlementId);
        }
    }

    /**
     * Submits an ordered list of block writes for {@code settlementId}, replacing any older
     * unfinished job for that same settlement. Small jobs execute immediately; large jobs
     * stream progressively across ticks.
     *
     * @param level        authoritative server level
     * @param settlementId owning settlement UUID
     * @param writes       ordered writes (removals -> solid bottom-up -> fixtures)
     * @return number of writes executed immediately
     */
    public static int submit(ServerLevel level, UUID settlementId, List<BlockWrite> writes) {
        if (level == null || settlementId == null || writes == null || writes.isEmpty()) {
            return 0;
        }
        cancel(level, settlementId);
        if (writes.size() <= SYNC_THRESHOLD) {
            return applyBatch(level, new ArrayDeque<>(writes), writes.size(), false);
        }
        Map<UUID, Deque<BlockWrite>> perLevel = QUEUES.computeIfAbsent(level, ignored -> new ConcurrentHashMap<>());
        Deque<BlockWrite> deque = new ArrayDeque<>(writes);
        // Apply the first slice right away so the player sees immediate visible progress!
        int immediate = applyBatch(level, deque, BLOCKS_PER_TICK, true);
        if (!deque.isEmpty()) {
            perLevel.put(settlementId, deque);
        }
        return immediate;
    }

    /**
     * NeoForge server-tick listener draining queued construction writes within {@value #BLOCKS_PER_TICK}.
     *
     * @param event post-tick event
     */
    public static void onServerTick(ServerTickEvent.Post event) {
        if (QUEUES.isEmpty()) {
            return;
        }
        for (Map.Entry<ServerLevel, Map<UUID, Deque<BlockWrite>>> levelEntry : QUEUES.entrySet()) {
            ServerLevel level = levelEntry.getKey();
            Map<UUID, Deque<BlockWrite>> jobs = levelEntry.getValue();
            if (jobs.isEmpty()) {
                continue;
            }
            int remainingBudget = BLOCKS_PER_TICK;
            boolean playSound = (level.getGameTime() % 4L) == 0L;
            for (Map.Entry<UUID, Deque<BlockWrite>> job : List.copyOf(jobs.entrySet())) {
                if (remainingBudget <= 0) {
                    break;
                }
                Deque<BlockWrite> deque = job.getValue();
                int applied = applyBatch(level, deque, remainingBudget, playSound);
                remainingBudget -= Math.max(1, applied);
                playSound = false;
                if (deque.isEmpty()) {
                    jobs.remove(job.getKey());
                }
            }
        }
    }

    /**
     * Flushes all remaining construction writes on server shutdown so no town saves half-built.
     *
     * @param event server stopping event
     */
    public static void onServerStopping(ServerStoppingEvent event) {
        for (Map.Entry<ServerLevel, Map<UUID, Deque<BlockWrite>>> levelEntry : QUEUES.entrySet()) {
            ServerLevel level = levelEntry.getKey();
            for (Deque<BlockWrite> deque : levelEntry.getValue().values()) {
                applyBatch(level, deque, deque.size(), false);
            }
        }
        QUEUES.clear();
    }

    /**
     * Cleans up queues when a level unloads.
     *
     * @param event level unload event
     */
    public static void onLevelUnload(LevelEvent.Unload event) {
        if (event.getLevel() instanceof ServerLevel serverLevel) {
            QUEUES.remove(serverLevel);
        }
    }

    /**
     * Determines the safe {@code Level#setBlock} flag for {@code state}: uses flag {@code 2}
     * for the first half of two-part blocks ({@code DoorBlock} lower, {@code BedBlock} foot) so
     * neighbor updates do not break the half before its partner is written immediately after.
     *
     * @param state target block state
     * @return {@code 2} or {@code 3}
     */
    static int safeFlagFor(BlockState state) {
        if (state.getBlock() instanceof DoorBlock && state.getValue(DoorBlock.HALF) == DoubleBlockHalf.LOWER) {
            return 2;
        }
        if (state.getBlock() instanceof BedBlock && state.getValue(BedBlock.PART) == BedPart.FOOT) {
            return 2;
        }
        return 3;
    }

    private static int applyBatch(ServerLevel level, Deque<BlockWrite> deque, int maxCount, boolean playSound) {
        int changed = 0;
        int processed = 0;
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        BlockPos soundPos = null;

        while (processed < maxCount && !deque.isEmpty()) {
            BlockWrite write = deque.pollFirst();
            processed++;
            IntPos pos = write.pos();
            cursor.set(pos.x(), pos.y(), pos.z());
            if (!level.isInWorldBounds(cursor)
                    || !level.getChunkSource().hasChunk(
                            SectionPos.blockToSectionCoord(pos.x()),
                            SectionPos.blockToSectionCoord(pos.z()))) {
                continue;
            }
            BlockState existing = level.getBlockState(cursor);
            if (existing.equals(write.state()) || existing.getDestroySpeed(level, cursor) < 0.0F) {
                continue;
            }
            if (level.setBlock(cursor, write.state(), write.flag())) {
                changed++;
                if (soundPos == null && !write.state().isAir()) {
                    soundPos = cursor.immutable();
                }
            }
            // Never split a paired door/bed across two different ticks!
            if (write.flag() == 2 && !deque.isEmpty()) {
                BlockWrite partner = deque.pollFirst();
                processed++;
                IntPos pPos = partner.pos();
                cursor.set(pPos.x(), pPos.y(), pPos.z());
                if (level.isInWorldBounds(cursor)
                        && level.getChunkSource().hasChunk(
                                SectionPos.blockToSectionCoord(pPos.x()),
                                SectionPos.blockToSectionCoord(pPos.z()))) {
                    BlockState pExisting = level.getBlockState(cursor);
                    if (pExisting.getDestroySpeed(level, cursor) >= 0.0F) {
                        if (level.setBlock(cursor, partner.state(), partner.flag())) {
                            changed++;
                        }
                    }
                }
            }
        }

        if (playSound && soundPos != null) {
            level.playSound(null, soundPos, SoundEvents.STONE_PLACE, SoundSource.BLOCKS, 0.7F, 0.95F);
        }
        return changed;
    }
}
