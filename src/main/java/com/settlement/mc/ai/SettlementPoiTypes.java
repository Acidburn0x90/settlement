package com.settlement.mc.ai;

import com.settlement.mc.SettlementMod;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.entity.ai.village.poi.PoiType;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.Set;

/**
 * Custom {@link PoiType} registrations for settlement infrastructure.
 */
public final class SettlementPoiTypes {

    /** Deferred register for point-of-interest types. */
    public static final DeferredRegister<PoiType> POI_TYPES =
            DeferredRegister.create(Registries.POINT_OF_INTEREST_TYPE, SettlementMod.MODID);

    /** Granary chest recognized by settlement haulers. */
    public static final DeferredHolder<PoiType, PoiType> GRANARY =
            POI_TYPES.register("granary",
                    () -> new PoiType(Set.copyOf(Blocks.CHEST.getStateDefinition().getPossibleStates()), 1, 1));

    private SettlementPoiTypes() {
    }
}
