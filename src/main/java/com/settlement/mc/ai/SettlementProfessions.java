package com.settlement.mc.ai;

import com.settlement.mc.SettlementMod;
import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.npc.villager.VillagerProfession;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.trading.TradeSet;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

import com.google.common.collect.ImmutableSet;

/**
 * Registers the settlement-only {@code granary_keeper} villager profession.
 * <p>
 * Trades are fully data-driven under {@code data/settlement/villager_trade/} and are attached to
 * this custom profession, so vanilla villager trade tables stay untouched.
 */
public final class SettlementProfessions {

    /** Deferred register for settlement villager professions. */
    public static final DeferredRegister<VillagerProfession> PROFESSIONS =
            DeferredRegister.create(Registries.VILLAGER_PROFESSION, SettlementMod.MODID);

    /** Granary keeper: buys grain and sells prepared food. */
    public static final DeferredHolder<VillagerProfession, VillagerProfession> GRANARY_KEEPER =
            PROFESSIONS.register("granary_keeper", SettlementProfessions::createGranaryKeeper);

    private SettlementProfessions() {
    }

    private static VillagerProfession createGranaryKeeper() {
        Int2ObjectMap<ResourceKey<TradeSet>> trades = new Int2ObjectOpenHashMap<>();
        for (int level = 1; level <= 5; level++) {
            trades.put(level, ResourceKey.create(
                    Registries.TRADE_SET,
                    Identifier.fromNamespaceAndPath(SettlementMod.MODID, "granary_keeper/level_" + level)
            ));
        }
        return new VillagerProfession(
                Component.translatable("entity.settlement.granary_keeper"),
                holder -> holder.is(SettlementPoiTypes.GRANARY.getKey()),
                holder -> holder.is(SettlementPoiTypes.GRANARY.getKey()),
                ImmutableSet.of(Items.WHEAT, Items.EMERALD, Items.BREAD),
                ImmutableSet.of(Blocks.CHEST),
                SoundEvents.VILLAGER_WORK_FARMER,
                trades
        );
    }

    /**
     * Assigns the granary-keeper profession to a villager.
     *
     * @param villager settlement villager
     */
    public static void assignGranaryKeeper(Villager villager) {
        if (villager == null) {
            throw new IllegalArgumentException("villager must not be null");
        }
        villager.setVillagerData(villager.getVillagerData().withProfession(GRANARY_KEEPER));
    }
}
