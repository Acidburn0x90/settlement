package com.settlement.sim.core.town;

import com.settlement.sim.core.GridPos;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Converts a settled {@link PheromoneGrid} into concrete road upgrades.
 * <p>
 * Pure-Java domain model with zero Minecraft dependencies.
 */
public final class RoadUpgrader {

    private RoadUpgrader() {
    }

    /**
     * One ordered road upgrade.
     *
     * @param pos       grid column
     * @param tier      target surface tier
     * @param pheromone concentration that triggered the upgrade
     */
    public record RoadCell(GridPos pos, PathTier tier, double pheromone) {
        /** Validates fields. */
        public RoadCell {
            if (pos == null || tier == null) {
                throw new IllegalArgumentException("pos and tier must not be null");
            }
            if (!Double.isFinite(pheromone) || pheromone < 0.0) {
                throw new IllegalArgumentException("pheromone must be finite and >= 0.0");
            }
        }
    }

    /**
     * Plans road upgrades for every tile at or above {@code minPheromone}.
     *
     * @param grid         pheromone field
     * @param minPheromone minimum concentration to consider ({@code 0.0..1.0})
     * @return ordered upgrades, west-to-east then north-to-south
     * @throws IllegalArgumentException if arguments are invalid
     */
    public static List<RoadCell> plan(PheromoneGrid grid, double minPheromone) {
        if (grid == null) {
            throw new IllegalArgumentException("grid must not be null");
        }
        if (!Double.isFinite(minPheromone) || minPheromone < 0.0 || minPheromone > PheromoneGrid.MAX_PHEROMONE) {
            throw new IllegalArgumentException("minPheromone must be within [0.0, 1.0]");
        }

        List<RoadCell> cells = new ArrayList<>();
        // Iterate x outer, z inner so emitted cells already match GridPos.compareTo order.
        for (int x = 0; x < grid.width(); x++) {
            for (int z = 0; z < grid.depth(); z++) {
                double value = grid.get(x, z);
                PathTier tier = PathTier.fromPheromone(value);
                if (tier != PathTier.NONE && value >= minPheromone) {
                    cells.add(new RoadCell(new GridPos(x, z), tier, value));
                }
            }
        }
        return List.copyOf(cells);
    }
}
