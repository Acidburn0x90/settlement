package com.settlement.sim.core;

import com.settlement.sim.core.town.FootprintMarkers;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FootprintMarkersTest {

    @Test
    @DisplayName("invalid dimensions or step are rejected")
    void rejectsInvalidArguments() {
        assertThrows(IllegalArgumentException.class, () -> FootprintMarkers.outline(0, 0, 0, 1, 1));
        assertThrows(IllegalArgumentException.class, () -> FootprintMarkers.outline(0, 0, 1, -1, 1));
        assertThrows(IllegalArgumentException.class, () -> FootprintMarkers.outline(0, 0, 4, 4, 0));
    }

    @Test
    @DisplayName("1x1 footprint has exactly one marker")
    void singleColumnHasOneMarker() {
        List<int[]> markers = FootprintMarkers.outline(5, -3, 1, 1, 4);
        assertEquals(1, markers.size());
        assertEquals(5, markers.get(0)[0]);
        assertEquals(-3, markers.get(0)[1]);
    }

    @Test
    @DisplayName("2x2 outline has four unique corner markers")
    void twoByTwoHasFourCorners() {
        List<int[]> markers = FootprintMarkers.outline(0, 0, 2, 2, 1);
        assertEquals(4, markers.size());
        Set<String> unique = new HashSet<>();
        for (int[] marker : markers) {
            unique.add(marker[0] + ":" + marker[1]);
        }
        assertEquals(4, unique.size());
    }

    @Test
    @DisplayName("32x32 outline at step 4 contains all four corners and no duplicates")
    void thirtyTwoOutline() {
        List<int[]> markers = FootprintMarkers.outline(10, 20, 32, 32, 4);
        Set<String> unique = new HashSet<>();
        for (int[] marker : markers) {
            assertTrue(unique.add(marker[0] + ":" + marker[1]), "duplicate marker");
            assertTrue(marker[0] >= 10 && marker[0] <= 41);
            assertTrue(marker[1] >= 20 && marker[1] <= 51);
        }
        assertTrue(unique.contains("10:20"));
        assertTrue(unique.contains("41:20"));
        assertTrue(unique.contains("10:51"));
        assertTrue(unique.contains("41:51"));
        assertTrue(markers.size() >= 32, "perimeter should carry multiple markers");
    }
}
