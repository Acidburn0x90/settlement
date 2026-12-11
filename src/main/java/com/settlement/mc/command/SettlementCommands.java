package com.settlement.mc.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.settlement.mc.adapter.SettlementLifecycleService;
import com.settlement.mc.persistence.ChunkCatchUp;
import com.settlement.mc.persistence.WorldLedgerSavedData;
import com.settlement.sim.core.town.Settlement;
import com.settlement.sim.core.town.SettlementSite;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

import java.util.Optional;

/**
 * Operator command suite ({@code /settlement list|info|evolve|simulate|remove}) for inspecting,
 * advancing, fast-forwarding, or dismantling chartered WFC settlements.
 */
public final class SettlementCommands {

    private SettlementCommands() {
    }

    /**
     * Registers {@code /settlement} subcommands on the NeoForge command dispatcher.
     *
     * @param event command registration event
     */
    public static void onRegisterCommands(RegisterCommandsEvent event) {
        register(event.getDispatcher());
    }

    private static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("settlement")
                .requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
                .then(Commands.literal("list").executes(ctx -> listSites(ctx.getSource())))
                .then(Commands.literal("info").executes(ctx -> siteInfo(ctx.getSource())))
                .then(Commands.literal("evolve").executes(ctx -> evolveNearest(ctx.getSource())))
                .then(Commands.literal("simulate")
                        .then(Commands.argument("shifts", IntegerArgumentType.integer(1, 2000))
                                .executes(ctx -> simulateShifts(
                                        ctx.getSource(), IntegerArgumentType.getInteger(ctx, "shifts")))))
                .then(Commands.literal("remove").executes(ctx -> removeNearest(ctx.getSource())))
        );
    }

    private static int listSites(CommandSourceStack source) {
        ServerLevel level = source.getLevel();
        WorldLedgerSavedData ledger = WorldLedgerSavedData.getOrCreate(level.getServer());
        if (ledger.getSites().isEmpty()) {
            source.sendSuccess(() -> Component.literal("No chartered settlements exist yet."), false);
            return 0;
        }
        for (SettlementSite site : ledger.getSites().values()) {
            Settlement model = ledger.getSettlements().get(site.settlementId());
            String popInfo = model != null
                    ? " | pop " + model.getTotalPopulation() + " | granary " + model.getStockpile().getCalorieUnits()
                    : "";
            source.sendSuccess(() -> Component.literal(
                    SettlementLifecycleService.stageLabel(site.grid().stage())
                            + " (" + site.grid().footprintBlocksWidth() + "x" + site.grid().footprintBlocksDepth() + ")"
                            + popInfo
                            + " at (" + site.centerX() + ", " + site.centerY() + ", " + site.centerZ() + ")"
            ), false);
        }
        return ledger.getSites().size();
    }

    private static int siteInfo(CommandSourceStack source) {
        ServerLevel level = source.getLevel();
        BlockPos pos = BlockPos.containing(source.getPosition());
        WorldLedgerSavedData ledger = WorldLedgerSavedData.getOrCreate(level.getServer());
        Optional<SettlementSite> nearest = SettlementLifecycleService.findSiteNear(
                ledger, pos.getX(), pos.getZ(), SettlementLifecycleService.DISMANTLE_RADIUS);
        if (nearest.isEmpty()) {
            source.sendFailure(Component.literal("No chartered settlement nearby."));
            return 0;
        }
        SettlementSite site = nearest.get();
        Settlement model = ledger.getSettlements().get(site.settlementId());
        String eco = model != null
                ? " | Pop: " + model.getTotalPopulation()
                + " | Granary: " + model.getStockpile().getCalorieUnits() + "/" + model.getStockpile().getCapacity()
                + " | Season: " + model.getClock().getCurrentSeason()
                + " (Day " + (model.getClock().getDayOfYear() + 1) + ")"
                : "";
        source.sendSuccess(() -> Component.literal(
                SettlementLifecycleService.stageLabel(site.grid().stage())
                        + " (" + site.grid().footprintBlocksWidth() + "x" + site.grid().footprintBlocksDepth() + ")"
                        + eco
                        + " centered at (" + site.centerX() + ", " + site.centerY() + ", " + site.centerZ() + ")"
        ), false);
        return 1;
    }

    private static int evolveNearest(CommandSourceStack source) {
        ServerLevel level = source.getLevel();
        BlockPos pos = BlockPos.containing(source.getPosition());
        WorldLedgerSavedData ledger = WorldLedgerSavedData.getOrCreate(level.getServer());
        Optional<SettlementSite> nearest = SettlementLifecycleService.findSiteNear(
                ledger, pos.getX(), pos.getZ(), SettlementLifecycleService.DISMANTLE_RADIUS);
        if (nearest.isEmpty()) {
            source.sendFailure(Component.literal("No chartered settlement nearby."));
            return 0;
        }
        return SettlementLifecycleService.evolveSite(level, ledger, nearest.get(), source.getPlayer()) ? 1 : 0;
    }

    private static int simulateShifts(CommandSourceStack source, int shifts) {
        ServerLevel level = source.getLevel();
        int evolved = ChunkCatchUp.simulateShifts(level, shifts, source.getPlayer());
        source.sendSuccess(() -> Component.literal(
                "Simulated " + shifts + " economic shifts across all settlements (" + evolved + " stage evolutions triggered)."
        ), false);
        return Math.max(1, evolved);
    }

    private static int removeNearest(CommandSourceStack source) {
        ServerLevel level = source.getLevel();
        BlockPos pos = BlockPos.containing(source.getPosition());
        return SettlementLifecycleService.dismantleNearest(level, pos, source.getPlayer()) ? 1 : 0;
    }
}
