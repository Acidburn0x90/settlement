package com.settlement.mc;

import com.settlement.mc.adapter.SettlementConstructionQueue;
import com.settlement.mc.ai.SettlementBrainInjector;
import com.settlement.mc.ai.SettlementMemories;
import com.settlement.mc.ai.SettlementPoiTypes;
import com.settlement.mc.ai.SettlementProfessions;
import com.settlement.mc.command.SettlementCommands;
import com.settlement.mc.item.DebugWandItem;
import com.settlement.mc.persistence.ChunkCatchUp;
import com.settlement.mc.persistence.ChunkSoilAttachment;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Tier 1 NeoForge mod entrypoint for {@code settlement}.
 * <p>
 * Responsible only for registering deferred content (items, POIs, memory modules,
 * professions, data attachments) and binding server lifecycle/tick listeners to the
 * pure-Java simulation core.
 */
@Mod(SettlementMod.MODID)
public final class SettlementMod {

    /** Unique lowercase mod identifier matching {@code neoforge.mods.toml}. */
    public static final String MODID = "settlement";

    /** Shared SLF4J logger scoped to the {@code settlement} mod ID. */
    public static final Logger LOGGER = LoggerFactory.getLogger(MODID);

    /** Deferred item registration for optional player charter tools. */
    public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(MODID);

    /** Debug wand evaluating and marking a 32x32 settlement build footprint. */
    public static final DeferredItem<DebugWandItem> DEBUG_WAND =
            ITEMS.registerItem("debug_wand", DebugWandItem::new);

    /**
     * Constructs the mod entrypoint; invoked automatically by NeoForge FML during mod loading.
     *
     * @param modEventBus  mod-specific event bus for deferred registration and setup lifecycle events
     * @param modContainer NeoForge metadata container providing mod version and config registration
     */
    public SettlementMod(IEventBus modEventBus, ModContainer modContainer) {
        ChunkSoilAttachment.ATTACHMENT_TYPES.register(modEventBus);
        SettlementMemories.ATTACHMENT_TYPES.register(modEventBus);
        SettlementMemories.MEMORY_MODULES.register(modEventBus);
        SettlementPoiTypes.POI_TYPES.register(modEventBus);
        SettlementProfessions.PROFESSIONS.register(modEventBus);
        ITEMS.register(modEventBus);

        NeoForge.EVENT_BUS.addListener(SettlementBrainInjector::onEntityJoin);
        NeoForge.EVENT_BUS.addListener(SettlementBrainInjector::onLevelUnload);
        NeoForge.EVENT_BUS.addListener(ChunkCatchUp::onChunkLoad);
        NeoForge.EVENT_BUS.addListener(ChunkCatchUp::onServerTick);
        NeoForge.EVENT_BUS.addListener(SettlementConstructionQueue::onServerTick);
        NeoForge.EVENT_BUS.addListener(SettlementConstructionQueue::onServerStopping);
        NeoForge.EVENT_BUS.addListener(SettlementConstructionQueue::onLevelUnload);
        NeoForge.EVENT_BUS.addListener(SettlementCommands::onRegisterCommands);

        LOGGER.info("Initializing {} ({})", MODID, modContainer.getModInfo().getVersion());
    }
}
