package com.settlement.sim.core.town;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * Space Syntax street-connectivity analysis.
 * <p>
 * Computes per-node connectivity (degree), mean depth (average BFS steps to all reachable
 * nodes), integration ({(n-1)/sumDepth}), and a normalised land-value proxy. Low-integration
 * peripheral nodes form the fringe belt where urban growth is least attractive.
 * <p>
 * Pure-Java domain model with zero Minecraft dependencies.
 */
public final class SpaceSyntax {

    /** Fraction of nodes with the lowest land value that form the fringe belt. */
    public static final double FRINGE_POPULATION_FRACTION = 0.25;

    private SpaceSyntax() {
    }

    /**
     * Complete analysis result.
     *
     * @param connectivity  node degree
     * @param meanDepth     average BFS depth to reachable nodes
     * @param integration   normalised integration value (higher means more central)
     * @param landValue     land-value proxy in {@code [0.0, 1.0]}
     * @param fringeBelt    peripheral nodes with low land value
     */
    public record Analysis(
            Map<Integer, Double> connectivity,
            Map<Integer, Double> meanDepth,
            Map<Integer, Double> integration,
            Map<Integer, Double> landValue,
            List<Integer> fringeBelt
    ) {
        /** Makes all maps and lists immutable. */
        public Analysis {
            connectivity = Map.copyOf(connectivity);
            meanDepth = Map.copyOf(meanDepth);
            integration = Map.copyOf(integration);
            landValue = Map.copyOf(landValue);
            fringeBelt = List.copyOf(fringeBelt);
        }
    }

    /**
     * Analyses an undirected street graph.
     *
     * @param graph adjacency map; neighbors missing from the key set, {@code null}, or self-loops are ignored
     * @return immutable {@link Analysis}
     * @throws NullPointerException     if {@code graph} is {@code null}
     * @throws IllegalArgumentException if {@code graph} contains a {@code null} key
     */
    public static Analysis analyze(Map<Integer, Set<Integer>> graph) {
        Objects.requireNonNull(graph, "graph");

        int n = graph.size();
        if (n == 0) {
            return new Analysis(Map.of(), Map.of(), Map.of(), Map.of(), List.of());
        }

        int[] nodeIds = new int[n];
        Map<Integer, Integer> indexOf = new HashMap<>(n * 2);
        int idx = 0;
        for (Integer key : graph.keySet()) {
            if (key == null) {
                throw new IllegalArgumentException("graph must not contain null keys");
            }
            nodeIds[idx] = key;
            indexOf.put(key, idx);
            idx++;
        }

        int[][] adj = new int[n][];
        int[] scratchNeighbors = new int[Math.max(16, n)];
        for (int i = 0; i < n; i++) {
            Set<Integer> rawNeighbors = graph.get(nodeIds[i]);
            if (rawNeighbors == null || rawNeighbors.isEmpty()) {
                adj[i] = new int[0];
                continue;
            }
            if (rawNeighbors.size() > scratchNeighbors.length) {
                scratchNeighbors = new int[rawNeighbors.size()];
            }
            int count = 0;
            for (Integer neighbor : rawNeighbors) {
                if (neighbor == null) {
                    continue;
                }
                Integer neighborIdx = indexOf.get(neighbor);
                if (neighborIdx != null && neighborIdx != i) {
                    scratchNeighbors[count++] = neighborIdx;
                }
            }
            adj[i] = java.util.Arrays.copyOf(scratchNeighbors, count);
        }

        Map<Integer, Double> connectivity = new HashMap<>(n * 2);
        Map<Integer, Double> meanDepth = new HashMap<>(n * 2);
        Map<Integer, Double> integration = new HashMap<>(n * 2);

        int[] dist = new int[n];
        int[] queue = new int[n];
        double maxIntegration = 0.0;

        for (int i = 0; i < n; i++) {
            int node = nodeIds[i];
            connectivity.put(node, (double) adj[i].length);

            java.util.Arrays.fill(dist, -1);
            dist[i] = 0;
            int head = 0;
            int tail = 0;
            queue[tail++] = i;

            long totalDepth = 0L;
            while (head < tail) {
                int current = queue[head++];
                int nextDepth = dist[current] + 1;
                for (int neighbor : adj[current]) {
                    if (dist[neighbor] < 0) {
                        dist[neighbor] = nextDepth;
                        totalDepth += nextDepth;
                        queue[tail++] = neighbor;
                    }
                }
            }

            int reached = tail - 1;
            if (reached <= 0 || totalDepth == 0L) {
                meanDepth.put(node, 0.0);
                integration.put(node, 0.0);
            } else {
                double nodeIntegration = (double) reached / totalDepth;
                meanDepth.put(node, (double) totalDepth / reached);
                integration.put(node, nodeIntegration);
                maxIntegration = Math.max(maxIntegration, nodeIntegration);
            }
        }

        Map<Integer, Double> landValue = new HashMap<>(n * 2);
        for (int i = 0; i < n; i++) {
            int node = nodeIds[i];
            double value = maxIntegration <= 0.0 ? 0.0 : integration.get(node) / maxIntegration;
            landValue.put(node, Math.clamp(value, 0.0, 1.0));
        }

        List<Integer> fringeBelt = new ArrayList<>();
        List<Integer> order = new ArrayList<>(landValue.keySet());
        order.sort((a, b) -> {
            int byValue = Double.compare(landValue.get(a), landValue.get(b));
            return byValue != 0 ? byValue : Integer.compare(a, b);
        });
        double lowest = landValue.get(order.get(0));
        double highest = landValue.get(order.get(order.size() - 1));
        if (highest > lowest) {
            int fringeCount = Math.max(1, (int) Math.ceil(order.size() * FRINGE_POPULATION_FRACTION));
            double cutoff = landValue.get(order.get(fringeCount - 1));
            for (Integer node : order) {
                if (landValue.get(node) <= cutoff) {
                    fringeBelt.add(node);
                }
            }
        }
        Collections.sort(fringeBelt);

        return new Analysis(connectivity, meanDepth, integration, landValue, fringeBelt);
    }
}
