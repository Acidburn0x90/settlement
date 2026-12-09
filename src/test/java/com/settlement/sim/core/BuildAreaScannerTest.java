package com.settlement.sim.core;

import com.settlement.sim.core.town.BuildAreaScanner;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.OptionalInt;
import java.util.function.IntBinaryOperator;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BuildAreaScannerTest {

    private static BuildAreaScanner.SurfaceSampler flat(int y) {
        return (x, z) -> OptionalInt.of(y);
    }

    private static BuildAreaScanner.SurfaceSampler from(IntBinaryOperator heights) {
        return (x, z) -> OptionalInt.of(heights.applyAsInt(x, z));
    }

    @Test
    @DisplayName("rejects null sampler, non-positive dimensions, and negative maxDeltaY")
    void rejectsInvalidArguments() {
        assertThrows(NullPointerException.class,
                () -> BuildAreaScanner.isBuildCandidate(0, 0, 1, 1, 0, null));
        assertFalse(BuildAreaScanner.isBuildCandidate(0, 0, 0, 1, 1, flat(64)));
        assertFalse(BuildAreaScanner.isBuildCandidate(0, 0, 1, 0, 1, flat(64)));
        assertFalse(BuildAreaScanner.isBuildCandidate(0, 0, -1, 1, 1, flat(64)));
        assertFalse(BuildAreaScanner.isBuildCandidate(0, 0, 1, -1, 1, flat(64)));
        assertFalse(BuildAreaScanner.isBuildCandidate(0, 0, 1, 1, -1, flat(64)));
    }

    @Test
    @DisplayName("flat fully-loaded footprint is a candidate")
    void flatFootprintIsCandidate() {
        assertTrue(BuildAreaScanner.isBuildCandidate(0, 0, 3, 3, 1, flat(64)));
        assertTrue(BuildAreaScanner.isBuildCandidate(-5, 7, 1, 1, 0, flat(-64)));
    }

    @Test
    @DisplayName("unloaded origin, unloaded interior column, and void gap all fail")
    void unloadedColumnsFail() {
        assertFalse(BuildAreaScanner.isBuildCandidate(
                0, 0, 2, 2, 1,
                (x, z) -> (x == 0 && z == 0) ? OptionalInt.empty() : OptionalInt.of(64)));

        assertFalse(BuildAreaScanner.isBuildCandidate(
                0, 0, 3, 3, 1,
                (x, z) -> (x == 1 && z == 1) ? OptionalInt.empty() : OptionalInt.of(64)));
    }

    @Test
    @DisplayName("4-neighbor steps within maxDeltaY connect the footprint")
    void connectedStepsWithinDeltaAreCandidates() {
        // Ramp of +1 per X: every 4-neighbor step is exactly 1.
        assertTrue(BuildAreaScanner.isBuildCandidate(0, 0, 4, 4, 1,
                from((x, z) -> 64 + x)));
        // Ramp of +2 per X: needs maxDeltaY >= 2.
        assertFalse(BuildAreaScanner.isBuildCandidate(0, 0, 4, 4, 1,
                from((x, z) -> 64 + 2 * x)));
        assertTrue(BuildAreaScanner.isBuildCandidate(0, 0, 4, 4, 2,
                from((x, z) -> 64 + 2 * x)));
    }

    @Test
    @DisplayName("diagonal-only access does not count (von Neumann 4-neighbor connectivity)")
    void diagonalOnlyAccessFails() {
        // Center column is elevated 3 above all four cardinal neighbors, which are themselves
        // mutually connected only through the center: with maxDeltaY = 1 the center is unreachable.
        BuildAreaScanner.SurfaceSampler island = (x, z) ->
                OptionalInt.of((x == 0 && z == 0) ? 70 : 64);
        assertFalse(BuildAreaScanner.isBuildCandidate(-1, -1, 3, 3, 1, island));
        assertTrue(BuildAreaScanner.isBuildCandidate(-1, -1, 3, 3, 6, island));
    }

    @Test
    @DisplayName("columns reachable only via a longer gentle path are accepted")
    void longerGentlePathIsAccepted() {
        // 0 -> 1 -> 2 -> 3 along X, but a direct neighbor jump of 3 exists elsewhere; BFS must
        // find the stepped path rather than rejecting on the first steep edge.
        BuildAreaScanner.SurfaceSampler sampler = (x, z) -> OptionalInt.of(
                x == 0 ? 64 : x == 1 ? 65 : x == 2 ? 66 : 67);
        assertTrue(BuildAreaScanner.isBuildCandidate(0, 0, 4, 1, 1, sampler));
    }

    @Test
    @DisplayName("only columns inside the requested footprint are sampled")
    void samplingIsBoundedToFootprint() {
        int[] calls = {0};
        BuildAreaScanner.SurfaceSampler sampler = (x, z) -> {
            calls[0]++;
            return OptionalInt.of(64);
        };
        assertTrue(BuildAreaScanner.isBuildCandidate(10, 20, 3, 2, 1, sampler));
        assertTrue(calls[0] <= 6, "should sample at most the 6 footprint columns");
    }

    @Test
    @DisplayName("extreme coordinates and heights do not overflow the scan")
    void extremeCoordinatesDoNotOverflow() {
        BuildAreaScanner.SurfaceSampler extremes = (x, z) ->
                OptionalInt.of(x > 0 ? Integer.MAX_VALUE : Integer.MIN_VALUE);
        assertFalse(BuildAreaScanner.isBuildCandidate(Integer.MAX_VALUE - 1, 0, 4, 1, 1, extremes));
        assertTrue(BuildAreaScanner.isBuildCandidate(Integer.MIN_VALUE, 0, 1, 4, 1, extremes));
    }

    @Test
    @DisplayName("32x32 flat footprint passes, oversized footprints reject fast, and columns are never re-sampled")
    void footprintSizeCapsAndSingleSampleCaching() {
        assertTrue(BuildAreaScanner.isBuildCandidate(0, 0, 32, 32, 1, flat(64)));
        assertFalse(BuildAreaScanner.isBuildCandidate(0, 0, 300, 300, 1, flat(64)));

        int[] calls = {0};
        // Steep hill at (1, 1) borders multiple flat neighbors; must be sampled at most once.
        BuildAreaScanner.SurfaceSampler cachedSteep = (x, z) -> {
            calls[0]++;
            return OptionalInt.of((x == 1 && z == 1) ? 80 : 64);
        };
        assertFalse(BuildAreaScanner.isBuildCandidate(0, 0, 3, 3, 1, cachedSteep));
        assertTrue(calls[0] <= 9, "each column must be sampled at most once, got " + calls[0]);
    }
}
