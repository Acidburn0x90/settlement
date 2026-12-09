package com.settlement.mc.adapter;

import com.settlement.sim.core.IntPos;
import com.settlement.sim.core.town.RoomValidator;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Bounded room flood-fill adapter backed by an authoritative {@link ServerLevel}.
 */
public final class RoomValidatorAdapter {

    private RoomValidatorAdapter() {
    }

    /**
     * Validates the room reachable from a doorway using the default 512-block air budget.
     *
     * @param level authoritative server level
     * @param door  doorway air position
     * @return immutable {@link RoomValidator.Result}
     */
    public static RoomValidator.Result validate(ServerLevel level, IntPos door) {
        if (level == null || door == null) {
            throw new IllegalArgumentException("level and door must not be null");
        }
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        return RoomValidator.validate(door, (x, y, z) -> classify(level, cursor, x, y, z));
    }

    /**
     * Validates the room reachable from a doorway with an explicit air budget.
     *
     * @param level         authoritative server level
     * @param door          doorway air position
     * @param maxAirBlocks  maximum room volume
     * @return immutable {@link RoomValidator.Result}
     */
    public static RoomValidator.Result validate(ServerLevel level, IntPos door, int maxAirBlocks) {
        if (level == null || door == null) {
            throw new IllegalArgumentException("level and door must not be null");
        }
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        return RoomValidator.validate(door, maxAirBlocks, (x, y, z) -> classify(level, cursor, x, y, z));
    }

    private static RoomValidator.Cell classify(
            ServerLevel level, BlockPos.MutableBlockPos cursor, int x, int y, int z) {
        if (y < level.getMinY() || y >= level.getMaxY()
                || !level.getChunkSource().hasChunk(
                        SectionPos.blockToSectionCoord(x), SectionPos.blockToSectionCoord(z))) {
            return RoomValidator.Cell.UNLOADED;
        }
        cursor.set(x, y, z);
        BlockState state = level.getBlockState(cursor);
        if (state.isAir()
                || (!state.blocksMotion() && state.getFluidState().isEmpty() && !state.is(BlockTags.DOORS))) {
            return RoomValidator.Cell.AIR;
        }
        return RoomValidator.Cell.SOLID;
    }
}
