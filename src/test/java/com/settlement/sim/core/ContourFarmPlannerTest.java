package com.settlement.sim.core;

import com.settlement.sim.core.town.ContourFarmPlanner;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.OptionalInt;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ContourFarmPlannerTest {

    @Test
    @DisplayName("flat 5x5 plateau flood-fills completely")
    void flatPlateau() {
        ContourFarmPlanner.HeightSampler flat = (x, z) ->
                x >= 0 && x <= 4 && z >= 0 && z <= 4 ? OptionalInt.of(64) : OptionalInt.empty();

        ContourFarmPlanner.FarmPlan plan = ContourFarmPlanner.plan(new GridPos(2, 2), flat, 100, 1);
        assertEquals(25, plan.cells().size());
        assertFalse(plan.truncated());
        assertTrue(plan.cells().contains(new GridPos(0, 0)));
        assertTrue(plan.cells().contains(new GridPos(4, 4)));
    }

    @Test
    @DisplayName("cliff columns beyond maxDeltaY are excluded")
    void cliffIsExcluded() {
        ContourFarmPlanner.HeightSampler cliff = (x, z) -> {
            if (x < 0 || x > 4 || z < 0 || z > 4) {
                return OptionalInt.empty();
            }
            return OptionalInt.of(x == 4 ? 70 : 64);
        };

        ContourFarmPlanner.FarmPlan plan = ContourFarmPlanner.plan(new GridPos(0, 0), cliff, 100, 1);
        assertEquals(20, plan.cells().size());
        assertTrue(plan.cells().stream().noneMatch(cell -> cell.x() == 4));
    }

    @Test
    @DisplayName("maxArea truncates the expansion")
    void areaBudgetTruncates() {
        ContourFarmPlanner.HeightSampler flat = (x, z) ->
                x >= 0 && x <= 9 && z >= 0 && z <= 9 ? OptionalInt.of(64) : OptionalInt.empty();

        ContourFarmPlanner.FarmPlan plan = ContourFarmPlanner.plan(new GridPos(0, 0), flat, 10, 0);
        assertEquals(10, plan.cells().size());
        assertTrue(plan.truncated());
    }

    @Test
    @DisplayName("unloaded seed yields an empty plan")
    void unloadedSeed() {
        ContourFarmPlanner.FarmPlan plan = ContourFarmPlanner.plan(
                new GridPos(0, 0), (x, z) -> OptionalInt.empty(), 10, 1);
        assertTrue(plan.cells().isEmpty());
        assertFalse(plan.truncated());
    }

    @Test
    @DisplayName("maxArea=1 surrounded by valid cells reports truncated=true and extreme heights avoid overflow")
    void singleCellTruncationAndExtremeHeights() {
        ContourFarmPlanner.FarmPlan oneCell = ContourFarmPlanner.plan(
                new GridPos(0, 0), (x, z) -> OptionalInt.of(64), 1, 0);
        assertEquals(1, oneCell.cells().size());
        assertTrue(oneCell.truncated());

        ContourFarmPlanner.FarmPlan extreme = ContourFarmPlanner.plan(
                new GridPos(0, 0),
                (x, z) -> (x == 0 && z == 0)
                        ? OptionalInt.of(Integer.MIN_VALUE)
                        : OptionalInt.of(Integer.MAX_VALUE),
                10,
                1
        );
        assertEquals(1, extreme.cells().size());
        assertFalse(extreme.truncated());
    }

    @Test
    @DisplayName("contour farm argument validation")
    void validation() {
        ContourFarmPlanner.HeightSampler sampler = (x, z) -> OptionalInt.of(64);
        assertThrows(NullPointerException.class, () -> ContourFarmPlanner.plan(null, sampler, 10, 1));
        assertThrows(NullPointerException.class, () -> ContourFarmPlanner.plan(new GridPos(0, 0), null, 10, 1));
        assertThrows(IllegalArgumentException.class, () -> ContourFarmPlanner.plan(new GridPos(0, 0), sampler, 0, 1));
        assertThrows(IllegalArgumentException.class, () -> ContourFarmPlanner.plan(new GridPos(0, 0), sampler, 10, -1));
    }
}
