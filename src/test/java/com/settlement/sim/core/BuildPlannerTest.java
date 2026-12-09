package com.settlement.sim.core;

import com.settlement.sim.core.town.BuildAction;
import com.settlement.sim.core.town.BuildPlanner;
import com.settlement.sim.core.town.BuildStep;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class BuildPlannerTest {

    @Test
    @DisplayName("clears run before placements and placements are ordered bottom-up")
    void executionOrder() {
        IntPos highPlace = new IntPos(0, 70, 0);
        IntPos lowPlace = new IntPos(0, 65, 0);
        IntPos waterHigh = new IntPos(5, 80, 5);
        IntPos waterLow = new IntPos(5, 60, 5);
        IntPos leaf = new IntPos(9, 90, 9);

        BuildPlanner.BuildPlan plan = BuildPlanner.plan(
                List.of(highPlace, lowPlace),
                List.of(waterLow, waterHigh),
                List.of(leaf)
        );

        List<BuildStep> steps = plan.steps();
        assertEquals(5, steps.size());

        // Liquids top-down first
        assertEquals(BuildAction.CLEAR_LIQUID, steps.get(0).action());
        assertEquals(waterHigh, steps.get(0).pos());
        assertEquals(waterLow, steps.get(1).pos());

        // Foliage next
        assertEquals(BuildAction.CLEAR_FOLIAGE, steps.get(2).action());
        assertEquals(leaf, steps.get(2).pos());

        // Placements bottom-up last
        assertEquals(BuildAction.PLACE, steps.get(3).action());
        assertEquals(lowPlace, steps.get(3).pos());
        assertEquals(highPlace, steps.get(4).pos());
    }

    @Test
    @DisplayName("duplicate steps are collapsed")
    void duplicatesCollapsed() {
        IntPos pos = new IntPos(1, 2, 3);
        BuildPlanner.BuildPlan plan = BuildPlanner.order(List.of(
                new BuildStep(pos, BuildAction.PLACE),
                new BuildStep(pos, BuildAction.PLACE)
        ));
        assertEquals(1, plan.size());
    }

    @Test
    @DisplayName("empty and single-step plans behave")
    void emptyAndSingle() {
        assertEquals(0, BuildPlanner.order(List.of()).size());
        assertEquals(1, BuildPlanner.order(List.of(
                new BuildStep(new IntPos(0, 0, 0), BuildAction.PLACE))).size());
    }

    @Test
    @DisplayName("extreme Y coordinates order cleanly without negation overflow")
    void extremeYOrderingNoOverflow() {
        BuildStep minClear = new BuildStep(new IntPos(0, Integer.MIN_VALUE, 0), BuildAction.CLEAR_LIQUID);
        BuildStep maxClear = new BuildStep(new IntPos(0, Integer.MAX_VALUE, 0), BuildAction.CLEAR_LIQUID);
        BuildPlanner.BuildPlan plan = BuildPlanner.order(List.of(minClear, maxClear));
        assertEquals(Integer.MAX_VALUE, plan.steps().get(0).pos().y());
        assertEquals(Integer.MIN_VALUE, plan.steps().get(1).pos().y());
    }

    @Test
    @DisplayName("null inputs and elements are rejected")
    void validation() {
        assertThrows(IllegalArgumentException.class, () -> BuildPlanner.order(null));
        assertThrows(IllegalArgumentException.class, () -> BuildPlanner.order(java.util.Arrays.asList((BuildStep) null)));
        assertThrows(IllegalArgumentException.class, () -> new BuildStep(null, BuildAction.PLACE));
        assertThrows(IllegalArgumentException.class, () -> new BuildStep(new IntPos(0, 0, 0), null));
        assertThrows(IllegalArgumentException.class, () -> BuildPlanner.plan(null, List.of(), List.of()));
    }
}
