package com.settlement.sim.core;

import com.settlement.sim.core.town.Household;
import com.settlement.sim.core.town.Settlement;
import com.settlement.sim.core.town.Stockpile;
import com.settlement.sim.core.world.OffscreenCatchUp;
import com.settlement.sim.core.world.SimClock;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class OffscreenCatchUpTest {

    @Test
    @DisplayName("elapsed ticks convert to whole shifts")
    void convertsTicksToShifts() {
        OffscreenCatchUp.Plan plan = OffscreenCatchUp.plan(0, 12_000, 6_000, 40_000);
        assertEquals(12_000, plan.elapsedTicks());
        assertEquals(2, plan.elapsedShifts());
        assertEquals(2, plan.simulatedShifts());
        assertFalse(plan.capped());

        OffscreenCatchUp.Plan partial = OffscreenCatchUp.plan(1_000, 1_000 + 6_000 * 3 - 1, 6_000, 40_000);
        assertEquals(2, partial.elapsedShifts());
    }

    @Test
    @DisplayName("the shift cap bounds catch-up work")
    void capBoundsWork() {
        OffscreenCatchUp.Plan plan = OffscreenCatchUp.plan(0, 6_000 * 500, 6_000, 10);
        assertEquals(500, plan.elapsedShifts());
        assertEquals(10, plan.simulatedShifts());
        assertTrue(plan.capped());
    }

    @Test
    @DisplayName("a clock that moves backwards simulates no shifts")
    void backwardsClock() {
        OffscreenCatchUp.Plan plan = OffscreenCatchUp.plan(10_000, 5_000, 6_000, 10);
        assertEquals(0, plan.elapsedTicks());
        assertEquals(0, plan.simulatedShifts());
        assertFalse(plan.capped());
    }

    @Test
    @DisplayName("apply advances the settlement clock by the simulated shifts")
    void applyAdvancesSettlement() {
        Settlement settlement = new Settlement(
                UUID.randomUUID(),
                new SimClock(),
                new Stockpile(10_000),
                List.of(new Household(UUID.randomUUID(), 2, 1)),
                42L
        );
        OffscreenCatchUp.Result result = OffscreenCatchUp.apply(settlement, 0, 3 * 6_000);
        assertEquals(3, result.plan().simulatedShifts());
        assertEquals(3, settlement.getClock().getTotalShifts());
    }

    @Test
    @DisplayName("nextWatermark preserves sub-shift remainders and advances past capped deltas")
    void nextWatermarkBehavior() {
        OffscreenCatchUp.Plan subShift = OffscreenCatchUp.plan(10_000, 15_999, 6_000, 40_000);
        assertEquals(10_000L, OffscreenCatchUp.nextWatermark(10_000, 15_999, subShift, 6_000));

        OffscreenCatchUp.Plan exactPlusRemainder = OffscreenCatchUp.plan(10_000, 24_500, 6_000, 40_000);
        assertEquals(22_000L, OffscreenCatchUp.nextWatermark(10_000, 24_500, exactPlusRemainder, 6_000));

        OffscreenCatchUp.Plan capped = OffscreenCatchUp.plan(0, 6_000 * 500, 6_000, 10);
        assertEquals(6_000 * 500L, OffscreenCatchUp.nextWatermark(0, 6_000 * 500, capped, 6_000));
    }

    @Test
    @DisplayName("shift index and argument validation")
    void validation() {
        assertEquals(2, OffscreenCatchUp.shiftAt(12_001, 6_000));
        assertThrows(IllegalArgumentException.class, () -> OffscreenCatchUp.plan(-1, 0, 6_000, 1));
        assertThrows(IllegalArgumentException.class, () -> OffscreenCatchUp.plan(0, 0, 0, 1));
        assertThrows(IllegalArgumentException.class, () -> OffscreenCatchUp.plan(0, 0, 6_000, -1));
        assertThrows(IllegalArgumentException.class, () -> OffscreenCatchUp.apply(null, 0, 1));
        assertThrows(IllegalArgumentException.class, () -> OffscreenCatchUp.shiftAt(-1, 6_000));
        assertThrows(IllegalArgumentException.class, () -> OffscreenCatchUp.nextWatermark(0, 0, null, 6_000));
    }
}
