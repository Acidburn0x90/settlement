package com.settlement.mc.item;

import com.settlement.mc.adapter.VoxelWorldAdapter;
import com.settlement.mc.ai.SettlementBrainInjector;
import com.settlement.mc.ai.SettlementMemories;
import com.settlement.sim.core.town.FootprintMarkers;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;

/**
 * Optional player charter wand: right-click a column to evaluate and mark a {@code 32x32}
 * settlement build footprint. Evaluation uses the pure 4-neighbor area scan; marker blocks are
 * placed only when the site is valid on an authoritative {@link ServerLevel} with flag {@code 3}
 * ({@code UPDATE_ALL}).
 */
public final class DebugWandItem extends Item {

    /** Side length of the evaluated and marked build footprint. */
    public static final int FOOTPRINT_SIZE = 32;

    /** Spacing between sparse perimeter marker blocks. */
    public static final int MARKER_STEP = 4;

    /** Maximum permitted elevation delta for the evaluated footprint. */
    public static final int MAX_DELTA_Y = 1;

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

        BlockPos clicked = context.getClickedPos();
        int originX = clicked.getX();
        int originZ = clicked.getZ();
        boolean candidate = new VoxelWorldAdapter(serverLevel).isAreaBuildCandidate(
                originX, originZ, FOOTPRINT_SIZE, FOOTPRINT_SIZE, MAX_DELTA_Y);

        if (!candidate) {
            player.sendSystemMessage(Component.literal(
                    "Settlement footprint (" + originX + ", " + originZ + ") is too steep, liquid, or unloaded."));
            return InteractionResult.SUCCESS;
        }

        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        for (int[] marker : FootprintMarkers.outline(
                originX, originZ, FOOTPRINT_SIZE, FOOTPRINT_SIZE, MARKER_STEP)) {
            int x = marker[0];
            int z = marker[1];
            if (!serverLevel.getChunkSource().hasChunk(
                    SectionPos.blockToSectionCoord(x), SectionPos.blockToSectionCoord(z))) {
                continue;
            }
            int y = serverLevel.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
            if (y < serverLevel.getMinY() || y >= serverLevel.getMaxY()) {
                continue;
            }
            cursor.set(x, y, z);
            serverLevel.setBlock(cursor, Blocks.GLOWSTONE.defaultBlockState(), 3);
        }

        BlockPos charterAnchor = new BlockPos(originX, clicked.getY(), originZ);
        AABB charterArea = new AABB(
                originX - FOOTPRINT_SIZE, clicked.getY() - 16.0, originZ - FOOTPRINT_SIZE,
                originX + FOOTPRINT_SIZE, clicked.getY() + 16.0, originZ + FOOTPRINT_SIZE
        );
        for (Villager villager : serverLevel.getEntitiesOfClass(Villager.class, charterArea)) {
            // Persist attachment and inject Activity.CORE behaviors first so all memory slots exist.
            villager.setData(SettlementMemories.CITIZEN_ATTACHMENT, true);
            SettlementBrainInjector.inject(villager);
            villager.getBrain().setMemory(SettlementMemories.SETTLEMENT_CITIZEN.get(), true);
            villager.getBrain().setMemory(SettlementMemories.SETTLEMENT_BUILD_TARGET.get(), charterAnchor);
        }

        player.sendSystemMessage(Component.literal(
                "Settlement footprint (" + originX + ", " + originZ + ") marked and chartered."));
        return InteractionResult.SUCCESS;
    }
}
