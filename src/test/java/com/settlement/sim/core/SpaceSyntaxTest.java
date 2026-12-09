package com.settlement.sim.core;

import com.settlement.sim.core.town.SpaceSyntax;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SpaceSyntaxTest {

    private static Map<Integer, Set<Integer>> lineGraph(int length) {
        Map<Integer, Set<Integer>> graph = new HashMap<>();
        for (int i = 0; i < length; i++) {
            graph.put(i, new HashSet<>());
        }
        for (int i = 0; i + 1 < length; i++) {
            graph.get(i).add(i + 1);
            graph.get(i + 1).add(i);
        }
        return graph;
    }

    @Test
    @DisplayName("middle of a line is most integrated and endpoints form the fringe belt")
    void lineGraphIntegration() {
        SpaceSyntax.Analysis analysis = SpaceSyntax.analyze(lineGraph(5));

        double center = analysis.integration().get(2);
        double inner = analysis.integration().get(1);
        double edge = analysis.integration().get(0);
        assertTrue(center > inner);
        assertTrue(inner > edge);
        assertEquals(2.0, analysis.connectivity().get(2), 1e-9);
        assertEquals(1.0, analysis.connectivity().get(0), 1e-9);
        assertEquals(1.0, analysis.landValue().get(2), 1e-9);

        assertEquals(List.of(0, 4), analysis.fringeBelt());
    }

    @Test
    @DisplayName("isolated nodes have zero integration and appear in the fringe belt")
    void isolatedNode() {
        Map<Integer, Set<Integer>> graph = lineGraph(3);
        graph.put(9, new HashSet<>());

        SpaceSyntax.Analysis analysis = SpaceSyntax.analyze(graph);
        assertEquals(0.0, analysis.integration().get(9), 1e-9);
        assertTrue(analysis.fringeBelt().contains(9));
        assertEquals(0.0, analysis.landValue().get(9), 1e-9);
    }

    @Test
    @DisplayName("fully connected graphs have no fringe belt")
    void fullyConnectedHasNoFringe() {
        Map<Integer, Set<Integer>> graph = new HashMap<>();
        graph.put(0, Set.of(1, 2));
        graph.put(1, Set.of(0, 2));
        graph.put(2, Set.of(0, 1));
        assertTrue(SpaceSyntax.analyze(graph).fringeBelt().isEmpty());
    }

    @Test
    @DisplayName("connectivity ignores missing neighbors, nulls, and self-loops, and rejects null keys")
    void connectivitySanitizesEdgesAndNullKeys() {
        Map<Integer, Set<Integer>> graph = new HashMap<>();
        Set<Integer> neighbors = new HashSet<>();
        neighbors.add(0);   // self-loop
        neighbors.add(1);   // valid edge
        neighbors.add(999); // dangling reference
        neighbors.add(null);
        graph.put(0, neighbors);
        graph.put(1, Set.of(0));

        SpaceSyntax.Analysis analysis = SpaceSyntax.analyze(graph);
        assertEquals(1.0, analysis.connectivity().get(0), 1e-9);
        assertEquals(1.0, analysis.connectivity().get(1), 1e-9);

        Map<Integer, Set<Integer>> withNullKey = new HashMap<>();
        withNullKey.put(null, Set.of());
        assertThrows(IllegalArgumentException.class, () -> SpaceSyntax.analyze(withNullKey));
    }

    @Test
    @DisplayName("empty graph and null validation")
    void emptyAndNull() {
        SpaceSyntax.Analysis empty = SpaceSyntax.analyze(Map.of());
        assertTrue(empty.integration().isEmpty());
        assertTrue(empty.fringeBelt().isEmpty());
        assertFalse(empty.landValue().values().stream().findAny().isPresent());
        assertThrows(NullPointerException.class, () -> SpaceSyntax.analyze(null));
    }
}
