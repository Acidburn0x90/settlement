package com.settlement.mc.item;

import com.settlement.mc.adapter.SettlementLifecycleService;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;

import java.util.function.Consumer;

/**
 * Settlement Charter Staff:
 * <ul>
 *   <li><b>Right-click ground:</b> Founds a 4-villager wool-tent outpost centered on the clicked
 *       block, or evolves an existing settlement in place ({@code HAMLET -> VILLAGE -> TOWN -> CITY -> REGION}).</li>
 *   <li><b>Sneak + Right-click (ground or air):</b> Dismantles the nearest settlement and restores terrain.</li>
 * </ul>
 * Uses ephemeral particles instead of permanent glowstone blocks.
 */
public final class DebugWandItem extends Item {

    public DebugWandItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        Level level = context.getLevel();
        Player player = context.getPlayer();
        if (!(level instanceof ServerLevel serverLevel) || player == null) {
            return InteractionResult.PASS;
        }
        if (player.isShiftKeyDown()) {
            SettlementLifecycleService.dismantleNearest(serverLevel, context.getClickedPos(), player);
            return InteractionResult.SUCCESS;
        }
        SettlementLifecycleService.foundOrEvolve(serverLevel, context.getClickedPos(), player);
        return InteractionResult.SUCCESS;
    }

    @Override
    public InteractionResult use(Level level, Player player, InteractionHand hand) {
        if (level instanceof ServerLevel serverLevel && player.isShiftKeyDown()) {
            SettlementLifecycleService.dismantleNearest(serverLevel, player.blockPosition(), player);
            return InteractionResult.SUCCESS;
        }
        return super.use(level, player, hand);
    }

    @SuppressWarnings("deprecation")
    @Override
    public void appendHoverText(
            ItemStack itemStack,
            Item.TooltipContext context,
            TooltipDisplay display,
            Consumer<Component> builder,
            TooltipFlag tooltipFlag
    ) {
        builder.accept(Component.literal("Right-click ground: Found 4-villager outpost or evolve stage")
                .withStyle(ChatFormatting.GREEN));
        builder.accept(Component.literal("Sneak + Right-click: Dismantle nearest settlement")
                .withStyle(ChatFormatting.YELLOW));
        builder.accept(Component.literal("Commands: /settlement list | info | evolve | remove")
                .withStyle(ChatFormatting.GRAY));
    }
}
