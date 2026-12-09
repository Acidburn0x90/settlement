package com.settlement.sim.core;

import com.settlement.sim.core.town.AcoPathwalker;
import com.settlement.sim.core.town.CostSurface;
import com.settlement.sim.core.town.PathTier;
import com.settlement.sim.core.town.PheromoneGrid;
import com.settlement.sim.core.town.RoadUpgrader;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AcoRoadTest {

    private static final CostSurface FLAT = pos -> 1.0;

    @Test
    @DisplayName("pheromone deposits clamp and evaporation decays concentration")
    void pheromoneGridBasics() {
        PheromoneGrid grid = new PheromoneGrid(4, 3);
        assertEquals(0.0, grid.get(0, 0));
        grid.deposit(0, 0, 0.6);
        assertEquals(0.6, grid.get(0, 0), 1e-9);
        grid.deposit(0, 0, 2.0);
        assertEquals(PheromoneGrid.MAX_PHEROMONE, grid.get(0, 0), 1e-9);

        grid.evaporate(0.5);
        assertEquals(0.5, grid.get(0, 0), 1e-9);
        assertEquals(0.5, grid.max(), 1e-9);
        assertEquals(0.5, grid.total(), 1e-9);
        assertEquals(new GridPos(0, 0), grid.strongest());

        assertThrows(IndexOutOfBoundsException.class, () -> grid.get(4, 0));
        assertEquals(0.0, grid.get(new GridPos(9, 9)), 1e-9);
    }

    @Test
    @DisplayName("walker reaches the goal on a flat surface without entering impassable tiles")
    void walkerReachesGoal() {
        PheromoneGrid grid = new PheromoneGrid(16, 16);
        AcoPathwalker walker = new AcoPathwalker(1.0, 2.0, 1, 0.1, grid);
        AcoPathwalker.PathResult result = walker.walk(new GridPos(0, 0), new GridPos(8, 0), FLAT, 64);

        assertTrue(result.reachedGoal());
        assertEquals(new GridPos(0, 0), result.path().get(0));
        assertEquals(new GridPos(8, 0), result.path().get(result.path().size() - 1));
        assertEquals(9, result.path().size());
        assertTrue(grid.total() > 0.0);
        assertTrue(grid.get(0, 0) > 0.0);
    }

    @Test
    @DisplayName("walker routes around impassable terrain through a gap")
    void walkerAvoidsObstacles() {
        CostSurface wallWithGap = pos -> {
            if (pos.x() == 2 && pos.z() != 1) {
                return Double.POSITIVE_INFINITY;
            }
            return 1.0;
        };
        AcoPathwalker walker = new AcoPathwalker(1.0, 2.0, 1, 0.0, null);
        AcoPathwalker.PathResult result = walker.walk(new GridPos(0, 0), new GridPos(4, 0), wallWithGap, 32);

        assertTrue(result.reachedGoal());
        for (GridPos pos : result.path()) {
            assertTrue(Double.isFinite(wallWithGap.cost(pos)), "path entered impassable tile " + pos);
        }
        assertTrue(result.path().contains(new GridPos(2, 1)));
    }

    @Test
    @DisplayName("walks are deterministic")
    void deterministicWalks() {
        AcoPathwalker walker = new AcoPathwalker(1.0, 2.0, 2, 0.0, null);
        var first = walker.walk(new GridPos(0, 0), new GridPos(6, 3), FLAT, 64);
        var second = walker.walk(new GridPos(0, 0), new GridPos(6, 3), FLAT, 64);
        assertEquals(first.path(), second.path());
    }

    @Test
    @DisplayName("road tiers and upgrade plans follow pheromone thresholds")
    void roadUpgrades() {
        PheromoneGrid grid = new PheromoneGrid(4, 1);
        grid.deposit(0, 0, 0.10);
        grid.deposit(1, 0, 0.30);
        grid.deposit(2, 0, 0.60);
        grid.deposit(3, 0, 0.90);

        List<RoadUpgrader.RoadCell> plan = RoadUpgrader.plan(grid, 0.0);
        assertEquals(3, plan.size());
        assertEquals(PathTier.DIRT, plan.get(0).tier());
        assertEquals(PathTier.GRAVEL, plan.get(1).tier());
        assertEquals(PathTier.COBBLE, plan.get(2).tier());

        assertEquals(2, RoadUpgrader.plan(grid, 0.50).size());
        assertEquals(0, RoadUpgrader.plan(grid, 0.95).size());

        assertEquals(PathTier.NONE, PathTier.fromPheromone(0.0));
        assertEquals(PathTier.DIRT, PathTier.fromPheromone(0.25));
        assertEquals(PathTier.GRAVEL, PathTier.fromPheromone(0.50));
        assertEquals(PathTier.COBBLE, PathTier.fromPheromone(0.75));
    }

    @Test
    @DisplayName("out-of-bounds deposit validates amount, evaporation clears dust, and high gamma stays finite")
    void edgeHardening() {
        PheromoneGrid grid = new PheromoneGrid(2, 2);
        assertThrows(IllegalArgumentException.class, () -> grid.deposit(new GridPos(99, 99), Double.NaN));
        assertThrows(IllegalArgumentException.class, () -> grid.deposit(new GridPos(99, 99), -1.0));

        grid.deposit(0, 0, 1.0);
        for (int i = 0; i < 40; i++) {
            grid.evaporate(0.5);
        }
        assertEquals(0.0, grid.get(0, 0));
        assertEquals(null, grid.strongest());

        AcoPathwalker steepGamma = new AcoPathwalker(1.0, 100.0, 1, 0.0, null);
        AcoPathwalker.PathResult result = steepGamma.walk(
                new GridPos(0, 0), new GridPos(2, 0), pos -> 0.0, 10);
        assertTrue(result.reachedGoal());
    }

    @Test
    @DisplayName("ACO and road argument validation")
    void validation() {
        assertThrows(IllegalArgumentException.class, () -> new PheromoneGrid(0, 1));
        assertThrows(IllegalArgumentException.class, () -> new PheromoneGrid(1, 1).evaporate(1.1));
        assertThrows(IllegalArgumentException.class, () -> new AcoPathwalker(-1, 1, 1, 0, null));
        assertThrows(IllegalArgumentException.class, () -> new AcoPathwalker(1, 1, 0, 0, null));
        assertThrows(IllegalArgumentException.class, () -> new AcoPathwalker(1, 1, 1, -0.1, null));
        assertThrows(IllegalArgumentException.class, () -> PathTier.fromPheromone(-0.1));
    }
}
