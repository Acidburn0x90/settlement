package com.settlement.sim.core;

import com.settlement.sim.core.town.RoomValidator;
import com.settlement.sim.core.town.RoomValidator.Cell;
import com.settlement.sim.core.town.RoomValidator.Result;
import com.settlement.sim.core.town.RoomValidator.Status;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RoomValidatorTest {

    private static RoomValidator.CellSampler enclosedCube(int min, int max) {
        return (x, y, z) -> x >= min && x <= max && y >= min && y <= max && z >= min && z <= max
                ? Cell.AIR
                : Cell.SOLID;
    }

    @Test
    @DisplayName("enclosed 3x3x3 room validates with 27 air blocks")
    void enclosedRoomIsValid() {
        Result result = RoomValidator.validate(new IntPos(1, 1, 1), enclosedCube(0, 2));
        assertTrue(result.valid());
        assertEquals(Status.VALID, result.status());
        assertEquals(27, result.airBlocks());
        assertFalse(result.truncated());
    }

    @Test
    @DisplayName("open world exceeds the air budget and reports TOO_LARGE")
    void openWorldIsTooLarge() {
        Result result = RoomValidator.validate(new IntPos(0, 0, 0), 16, (x, y, z) -> Cell.AIR);
        assertEquals(Status.TOO_LARGE, result.status());
        assertEquals(16, result.airBlocks());
        assertTrue(result.truncated());
    }

    @Test
    @DisplayName("touching an unloaded voxel aborts with UNLOADED")
    void unloadedVoxelAborts() {
        Result result = RoomValidator.validate(new IntPos(0, 0, 0), (x, y, z) -> {
            if (x == 0 && y == 0 && z == 0) {
                return Cell.AIR;
            }
            return Cell.UNLOADED;
        });
        assertEquals(Status.UNLOADED, result.status());
        assertFalse(result.valid());
    }

    @Test
    @DisplayName("non-air doorway is rejected without scanning")
    void nonAirDoorIsRejected() {
        Result result = RoomValidator.validate(new IntPos(0, 0, 0), (x, y, z) -> Cell.SOLID);
        assertEquals(Status.NOT_AIR, result.status());
        assertEquals(0, result.airBlocks());
    }

    @Test
    @DisplayName("counter validates bounds, nulls, and non-positive budget")
    void argumentValidation() {
        RoomValidator.CellSampler sampler = (x, y, z) -> Cell.SOLID;
        assertThrows(IllegalArgumentException.class, () -> RoomValidator.validate(new IntPos(0, 0, 0), 0, sampler));
        assertThrows(NullPointerException.class, () -> RoomValidator.validate(null, sampler));
        assertThrows(NullPointerException.class, () -> RoomValidator.validate(new IntPos(0, 0, 0), null));
    }

    @Test
    @DisplayName("flood-fill uses six cardinal neighbors, not diagonals")
    void floodFillIsSixNeighbor() {
        // Thin 1-wide corridor of air along X; diagonal cells are solid and unreachable
        RoomValidator.CellSampler corridor = (x, y, z) -> y == 0 && z == 0 && x >= 0 && x <= 3 ? Cell.AIR : Cell.SOLID;
        Result result = RoomValidator.validate(new IntPos(0, 0, 0), corridor);
        assertTrue(result.valid());
        assertEquals(4, result.airBlocks());
    }

    @Test
    @DisplayName("shared solid boundary voxels are sampled at most once")
    void solidBoundaryIsCached() {
        java.util.Set<IntPos> sampled = new java.util.HashSet<>();
        int[] duplicates = {0};
        Result result = RoomValidator.validate(new IntPos(0, 0, 0), (x, y, z) -> {
            if (!sampled.add(new IntPos(x, y, z))) {
                duplicates[0]++;
            }
            return x >= 0 && x <= 1 && y >= 0 && y <= 1 && z >= 0 && z <= 1 ? Cell.AIR : Cell.SOLID;
        });
        assertTrue(result.valid());
        assertEquals(8, result.airBlocks());
        assertEquals(0, duplicates[0]);
    }
}
