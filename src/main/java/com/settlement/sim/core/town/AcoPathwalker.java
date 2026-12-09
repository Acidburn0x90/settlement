package com.settlement.sim.core.town;

import com.settlement.sim.core.GridPos;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Virtual ant-colony desire-line pathwalker.
 * <p>
 * Each step scores reachable neighbors inside the sensing radius {@code s_R} by
 * {@code pheromone^beta / cost^gamma}, moves to the best tile, and deposits trail pheromone.
 * Higher {@code beta} reinforces established desire lines; higher {@code gamma} favours
 * low-cost terrain (contour hugging).
 * <p>
 * Pure-Java domain model with zero Minecraft dependencies.
 */
public final class AcoPathwalker {

    /** Default pheromone influence exponent. */
    public static final double DEFAULT_BETA = 1.0;

    /** Default terrain-cost influence exponent. */
    public static final double DEFAULT_GAMMA = 2.0;

    /** Default trail deposited per traversed tile. */
    public static final double DEFAULT_DEPOSIT = 0.1;

    /** Lower bound used when a tile has no pheromone. */
    public static final double MIN_TRACE = 1.0e-6;

    /** Lower bound used for finite but zero traversal costs. */
    public static final double MIN_COST = 1.0e-6;

    /**
     * Outcome of one walk.
     *
     * @param path        tiles visited, starting with the origin
     * @param reachedGoal whether the goal was entered
     * @param steps       number of moves performed
     */
    public record PathResult(List<GridPos> path, boolean reachedGoal, int steps) {
        /** Defensively copies the path. */
        public PathResult {
            path = List.copyOf(path);
        }
    }

    private final double beta;
    private final double gamma;
    private final int sensingRadius;
    private final double depositAmount;
    private final PheromoneGrid grid;

    /**
     * Creates a walker.
     *
     * @param beta          pheromone exponent ({@code >= 0.0})
     * @param gamma         cost exponent ({@code >= 0.0})
     * @param sensingRadius neighbor radius in tiles ({@code >= 1})
     * @param depositAmount pheromone deposited per move ({@code >= 0.0})
     * @param grid          shared pheromone grid, or {@code null} for a pheromone-free walk
     * @throws IllegalArgumentException if any argument is invalid
     */
    public AcoPathwalker(double beta, double gamma, int sensingRadius, double depositAmount, PheromoneGrid grid) {
        if (!Double.isFinite(beta) || beta < 0.0) {
            throw new IllegalArgumentException("beta must be finite and >= 0.0");
        }
        if (!Double.isFinite(gamma) || gamma < 0.0) {
            throw new IllegalArgumentException("gamma must be finite and >= 0.0");
        }
        if (sensingRadius < 1) {
            throw new IllegalArgumentException("sensingRadius must be >= 1");
        }
        if (!Double.isFinite(depositAmount) || depositAmount < 0.0) {
            throw new IllegalArgumentException("depositAmount must be finite and >= 0.0");
        }
        this.beta = beta;
        this.gamma = gamma;
        this.sensingRadius = sensingRadius;
        this.depositAmount = depositAmount;
        this.grid = grid;
    }

    /**
     * Walks from {@code start} toward {@code goal}.
     *
     * @param start    origin column
     * @param goal     destination column
     * @param surface  traversal cost surface
     * @param maxSteps maximum number of moves ({@code > 0})
     * @return immutable {@link PathResult}
     * @throws IllegalArgumentException if arguments are invalid
     */
    public PathResult walk(GridPos start, GridPos goal, CostSurface surface, int maxSteps) {
        if (start == null || goal == null || surface == null) {
            throw new IllegalArgumentException("start, goal, and surface must not be null");
        }
        if (maxSteps <= 0) {
            throw new IllegalArgumentException("maxSteps must be > 0");
        }

        List<GridPos> path = new ArrayList<>();
        Set<GridPos> visited = new HashSet<>();
        GridPos current = start;
        path.add(current);
        visited.add(current);
        this.deposit(current);

        for (int step = 0; step < maxSteps; step++) {
            if (current.equals(goal)) {
                return new PathResult(path, true, step);
            }
            GridPos next = this.chooseNext(current, goal, surface, visited);
            if (next == null) {
                return new PathResult(path, false, step);
            }
            current = next;
            path.add(current);
            visited.add(current);
            this.deposit(current);
        }
        return new PathResult(path, current.equals(goal), maxSteps);
    }

    private GridPos chooseNext(GridPos current, GridPos goal, CostSurface surface, Set<GridPos> visited) {
        GridPos best = null;
        double bestScore = -1.0;

        for (int dz = -this.sensingRadius; dz <= this.sensingRadius; dz++) {
            for (int dx = -this.sensingRadius; dx <= this.sensingRadius; dx++) {
                if (dx == 0 && dz == 0) {
                    continue;
                }
                long nx = (long) current.x() + dx;
                long nz = (long) current.z() + dz;
                if (nx < Integer.MIN_VALUE || nx > Integer.MAX_VALUE
                        || nz < Integer.MIN_VALUE || nz > Integer.MAX_VALUE) {
                    continue;
                }
                GridPos candidate = new GridPos((int) nx, (int) nz);
                if (visited.contains(candidate)) {
                    continue;
                }
                double cost = surface.cost(candidate);
                if (!Double.isFinite(cost) || cost < 0.0) {
                    continue;
                }
                double score = this.score(candidate, goal, cost);
                if (score > bestScore) {
                    bestScore = score;
                    best = candidate;
                }
            }
        }
        return best;
    }

    private double score(GridPos candidate, GridPos goal, double cost) {
        double trace = this.grid == null ? MIN_TRACE : Math.max(this.grid.get(candidate), MIN_TRACE);
        // Goal proximity supplies the greedy ACO heuristic so walks make progress instead of wandering.
        double heuristic = 1.0 / (1.0 + candidate.distance(goal));
        double numerator = fastPow(trace, this.beta) * heuristic;
        double denominator = Math.max(fastPow(Math.max(cost, MIN_COST), this.gamma), 1.0e-300);
        double result = numerator / denominator;
        if (!Double.isFinite(result) || result < 0.0) {
            return result == Double.POSITIVE_INFINITY ? Double.MAX_VALUE : 0.0;
        }
        return result;
    }

    private static double fastPow(double base, double exp) {
        if (exp == 0.0) {
            return 1.0;
        }
        if (exp == 1.0) {
            return base;
        }
        if (exp == 2.0) {
            return base * base;
        }
        return Math.pow(base, exp);
    }

    private void deposit(GridPos pos) {
        if (this.grid != null && this.depositAmount > 0.0) {
            this.grid.deposit(pos, this.depositAmount);
        }
    }

    /** @return pheromone exponent */
    public double beta() {
        return this.beta;
    }

    /** @return cost exponent */
    public double gamma() {
        return this.gamma;
    }

    /** @return sensing radius in tiles */
    public int sensingRadius() {
        return this.sensingRadius;
    }
}
