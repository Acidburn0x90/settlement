package com.settlement.mc.ai;

import com.mojang.serialization.Codec;
import com.settlement.mc.SettlementMod;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

import java.util.Optional;
import java.util.function.Supplier;

/**
 * Custom villager {@link MemoryModuleType} and entity {@link AttachmentType} registrations used
 * by the settlement brain hook.
 * <p>
 * {@link #CITIZEN_ATTACHMENT} persists settlement citizenship across world saves and
 * {@code Villager#refreshBrain} calls without serializing anything onto vanilla villagers.
 */
public final class SettlementMemories {

    /** Deferred register for settlement memory modules. */
    public static final DeferredRegister<MemoryModuleType<?>> MEMORY_MODULES =
            DeferredRegister.create(Registries.MEMORY_MODULE_TYPE, SettlementMod.MODID);

    /** Deferred register for entity-level settlement attachments. */
    public static final DeferredRegister<AttachmentType<?>> ATTACHMENT_TYPES =
            DeferredRegister.create(NeoForgeRegistries.ATTACHMENT_TYPES, SettlementMod.MODID);

    /** Persistent entity attachment marking chartered citizens (only serialized when {@code true}). */
    public static final Supplier<AttachmentType<Boolean>> CITIZEN_ATTACHMENT =
            ATTACHMENT_TYPES.register(
                    "settlement_citizen",
                    () -> AttachmentType.builder(() -> Boolean.FALSE)
                            .serialize(Codec.BOOL.fieldOf("citizen"), Boolean::booleanValue)
                            .build()
            );

    /** Marks a villager as a citizen of a custom settlement. */
    public static final DeferredHolder<MemoryModuleType<?>, MemoryModuleType<Boolean>> SETTLEMENT_CITIZEN =
            MEMORY_MODULES.register("settlement_citizen", () -> new MemoryModuleType<>(Optional.of(Codec.BOOL)));

    /** Current crop/granary work target assigned by the settlement planner. */
    public static final DeferredHolder<MemoryModuleType<?>, MemoryModuleType<BlockPos>> SETTLEMENT_TASK_TARGET =
            MEMORY_MODULES.register("settlement_task_target",
                    () -> new MemoryModuleType<>(Optional.of(BlockPos.CODEC)));

    /** Dedicated construction target so builders never treat crop/granary work as build sites. */
    public static final DeferredHolder<MemoryModuleType<?>, MemoryModuleType<BlockPos>> SETTLEMENT_BUILD_TARGET =
            MEMORY_MODULES.register("settlement_build_target",
                    () -> new MemoryModuleType<>(Optional.of(BlockPos.CODEC)));

    private SettlementMemories() {
    }
}
