package com.settlement.mc.adapter;

import com.settlement.sim.core.town.ColumnSlope;
import net.minecraft.world.level.Level;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class VoxelWorldAdapterTest {

    @Test
    @DisplayName("constructors reject null Level and null HeightSampler")
    void constructorsRejectNulls() {
        assertThrows(IllegalArgumentException.class, () -> new VoxelWorldAdapter((Level) null));
        assertThrows(IllegalArgumentException.class, () -> new VoxelWorldAdapter((VoxelWorldAdapter.HeightSampler) null));
    }

    @Test
    @DisplayName("isWithinWorldBounds validates [-30_000_000, 30_000_000) without overflow")
    void worldBoundsValidation() {
        assertTrue(VoxelWorldAdapter.isWithinWorldBounds(-30_000_000, -30_000_000));
        assertTrue(VoxelWorldAdapter.isWithinWorldBounds(29_999_999, 29_999_999));

        assertFalse(VoxelWorldAdapter.isWithinWorldBounds(30_000_000, 0));
        assertFalse(VoxelWorldAdapter.isWithinWorldBounds(0, 30_000_000));
        assertFalse(VoxelWorldAdapter.isWithinWorldBounds(-30_000_001, 0));
        assertFalse(VoxelWorldAdapter.isWithinWorldBounds(0, -30_000_001));
        assertFalse(VoxelWorldAdapter.isWithinWorldBounds(Integer.MAX_VALUE, 0));
        assertFalse(VoxelWorldAdapter.isWithinWorldBounds(Integer.MIN_VALUE, 0));
    }

    @Test
    @DisplayName("flat plane yields surfaceY and zero slopeGradient")
    void flatPlaneHasZeroSlope() {
        VoxelWorldAdapter adapter = new VoxelWorldAdapter((x, z) -> OptionalInt.of(64));

        ColumnSlope result = adapter.scanColumnSlope(0, 0).orElseThrow();
        assertEquals(64, result.surfaceY());
        assertEquals(0.0, result.slopeGradient(), 1e-9);
    }

    @Test
    @DisplayName("uniform East-West ramp yields exact central-difference slope 1.0")
    void uniformEastWestRamp() {
        VoxelWorldAdapter adapter = new VoxelWorldAdapter((x, z) -> OptionalInt.of(64 + x));

        ColumnSlope result = adapter.scanColumnSlope(10, 0).orElseThrow();
        assertEquals(74, result.surfaceY());
        assertEquals(1.0, result.slopeGradient(), 1e-9);
    }

    @Test
    @DisplayName("uniform steep North-South ramp yields slope 2.0")
    void uniformNorthSouthSteepRamp() {
        VoxelWorldAdapter adapter = new VoxelWorldAdapter((x, z) -> OptionalInt.of(64 - 2 * z));

        ColumnSlope result = adapter.scanColumnSlope(0, 5).orElseThrow();
        assertEquals(54, result.surfaceY());
        assertEquals(2.0, result.slopeGradient(), 1e-9);
    }

    @Test
    @DisplayName("diagonal ramp yields Euclidean gradient magnitude sqrt(2)")
    void diagonalRampGradient() {
        VoxelWorldAdapter adapter = new VoxelWorldAdapter((x, z) -> OptionalInt.of(64 + x + z));

        ColumnSlope result = adapter.scanColumnSlope(3, -2).orElseThrow();
        assertEquals(65, result.surfaceY());
        assertEquals(Math.sqrt(2.0), result.slopeGradient(), 1e-9);
    }

    @Test
    @DisplayName("1-block step edge yields central-difference gradient 0.5")
    void oneBlockStepEdge() {
        VoxelWorldAdapter adapter = new VoxelWorldAdapter((x, z) -> OptionalInt.of(x < 0 ? 64 : 65));

        ColumnSlope result = adapter.scanColumnSlope(0, 0).orElseThrow();
        assertEquals(65, result.surfaceY());
        assertEquals(0.5, result.slopeGradient(), 1e-9);
    }

    @Test
    @DisplayName("one-sided fallback preserves true ramp gradient when any cardinal neighbor is unloaded")
    void oneSidedBoundaryFallback() {
        VoxelWorldAdapter missingEast = new VoxelWorldAdapter(
                (x, z) -> x > 0 ? OptionalInt.empty() : OptionalInt.of(64 + x)
        );
        ColumnSlope eastEdge = missingEast.scanColumnSlope(0, 0).orElseThrow();
        assertEquals(64, eastEdge.surfaceY());
        assertEquals(1.0, eastEdge.slopeGradient(), 1e-9);

        VoxelWorldAdapter missingWest = new VoxelWorldAdapter(
                (x, z) -> x < 0 ? OptionalInt.empty() : OptionalInt.of(64 + x)
        );
        ColumnSlope westEdge = missingWest.scanColumnSlope(0, 0).orElseThrow();
        assertEquals(64, westEdge.surfaceY());
        assertEquals(1.0, westEdge.slopeGradient(), 1e-9);

        VoxelWorldAdapter missingSouth = new VoxelWorldAdapter(
                (x, z) -> z > 0 ? OptionalInt.empty() : OptionalInt.of(64 + z)
        );
        ColumnSlope southEdge = missingSouth.scanColumnSlope(0, 0).orElseThrow();
        assertEquals(64, southEdge.surfaceY());
        assertEquals(1.0, southEdge.slopeGradient(), 1e-9);

        VoxelWorldAdapter missingNorth = new VoxelWorldAdapter(
                (x, z) -> z < 0 ? OptionalInt.empty() : OptionalInt.of(64 + z)
        );
        ColumnSlope northEdge = missingNorth.scanColumnSlope(0, 0).orElseThrow();
        assertEquals(64, northEdge.surfaceY());
        assertEquals(1.0, northEdge.slopeGradient(), 1e-9);
    }

    @Test
    @DisplayName("isolated loaded column with four unloaded neighbors defaults to zero gradient")
    void isolatedSingleColumn() {
        VoxelWorldAdapter adapter = new VoxelWorldAdapter(
                (x, z) -> (x == 5 && z == -3) ? OptionalInt.of(72) : OptionalInt.empty()
        );

        ColumnSlope result = adapter.scanColumnSlope(5, -3).orElseThrow();
        assertEquals(72, result.surfaceY());
        assertEquals(0.0, result.slopeGradient(), 1e-9);
    }

    @Test
    @DisplayName("unloaded center column returns Optional.empty() without querying cardinal neighbors")
    void unloadedCenterSkipsNeighborQueries() {
        AtomicInteger calls = new AtomicInteger();
        VoxelWorldAdapter adapter = new VoxelWorldAdapter((x, z) -> {
            calls.incrementAndGet();
            return OptionalInt.empty();
        });

        Optional<ColumnSlope> result = adapter.scanColumnSlope(12, -8);
        assertTrue(result.isEmpty());
        assertEquals(1, calls.get());
    }

    @Test
    @DisplayName("out-of-world-bounds center coordinates return Optional.empty() with zero sampler queries")
    void outOfBoundsCenterReturnsEmptyWithoutSampling() {
        AtomicInteger calls = new AtomicInteger();
        VoxelWorldAdapter adapter = new VoxelWorldAdapter((x, z) -> {
            calls.incrementAndGet();
            return OptionalInt.of(64);
        });

        assertTrue(adapter.scanColumnSlope(30_000_000, 0).isEmpty());
        assertTrue(adapter.scanColumnSlope(-30_000_001, 0).isEmpty());
        assertTrue(adapter.scanColumnSlope(Integer.MAX_VALUE, Integer.MAX_VALUE).isEmpty());
        assertTrue(adapter.scanColumnSlope(Integer.MIN_VALUE, Integer.MIN_VALUE).isEmpty());
        assertEquals(0, calls.get());
    }

    @Test
    @DisplayName("world-border columns use one-sided difference without querying out-of-bounds neighbors")
    void worldBorderColumnsSkipOutOfBoundsNeighbors() {
        List<int[]> queried = new ArrayList<>();
        VoxelWorldAdapter adapter = new VoxelWorldAdapter((x, z) -> {
            queried.add(new int[]{x, z});
            if (x == 29_999_999) {
                return OptionalInt.of(70);
            }
            if (x == 29_999_998) {
                return OptionalInt.of(69);
            }
            if (x == -30_000_000) {
                return OptionalInt.of(64);
            }
            if (x == -29_999_999) {
                return OptionalInt.of(65);
            }
            return OptionalInt.of(70);
        });

        ColumnSlope maxBorder = adapter.scanColumnSlope(29_999_999, 0).orElseThrow();
        assertEquals(70, maxBorder.surfaceY());
        assertEquals(1.0, maxBorder.slopeGradient(), 1e-9);

        ColumnSlope minBorder = adapter.scanColumnSlope(-30_000_000, 0).orElseThrow();
        assertEquals(64, minBorder.surfaceY());
        assertEquals(1.0, minBorder.slopeGradient(), 1e-9);

        assertFalse(
                queried.stream().anyMatch(coord -> coord[0] >= 30_000_000 || coord[0] < -30_000_000),
                "Out-of-bounds neighbor should never be passed to heightSampler"
        );
    }

    @Test
    @DisplayName("isAreaBuildCandidate delegates to the bounded 4-neighbor scan")
    void areaBuildCandidateDelegatesToScan() {
        VoxelWorldAdapter flat = new VoxelWorldAdapter((x, z) -> OptionalInt.of(64));
        assertTrue(flat.isAreaBuildCandidate(0, 0, 4, 4, 1));
        assertFalse(flat.isAreaBuildCandidate(0, 0, 0, 4, 1));

        VoxelWorldAdapter gapped = new VoxelWorldAdapter(
                (x, z) -> (x == 1 && z == 1) ? OptionalInt.empty() : OptionalInt.of(64));
        assertFalse(gapped.isAreaBuildCandidate(0, 0, 3, 3, 1));

        AtomicInteger calls = new AtomicInteger();
        VoxelWorldAdapter outOfBounds = new VoxelWorldAdapter((x, z) -> {
            calls.incrementAndGet();
            return OptionalInt.of(64);
        });
        assertFalse(outOfBounds.isAreaBuildCandidate(30_000_000, 0, 1, 1, 1));
        assertEquals(0, calls.get());
    }

    @Test
    @DisplayName("isAreaBuildCandidate rejects liquid or non-buildable tiles even when surface height is flat")
    void areaBuildCandidateRejectsNonBuildableColumns() {
        VoxelWorldAdapter liquidInCenter = new VoxelWorldAdapter(
                (x, z) -> OptionalInt.of(64),
                (x, z) -> (x == 1 && z == 1) ? OptionalInt.empty() : OptionalInt.of(64)
        );
        assertEquals(64, liquidInCenter.scanColumnSlope(1, 1).orElseThrow().surfaceY());
        assertFalse(liquidInCenter.isAreaBuildCandidate(0, 0, 3, 3, 1));
        assertThrows(IllegalArgumentException.class, () -> new VoxelWorldAdapter((x, z) -> OptionalInt.of(64), null));
    }

    @Test
    @DisplayName("extreme int heights compute widened double central difference without int overflow")
    void extremeIntHeightsDoNotOverflow() {
        VoxelWorldAdapter adapter = new VoxelWorldAdapter((x, z) -> {
            if (x == -1 && z == 0) {
                return OptionalInt.of(Integer.MIN_VALUE);
            }
            if (x == 1 && z == 0) {
                return OptionalInt.of(Integer.MAX_VALUE);
            }
            return OptionalInt.of(0);
        });

        ColumnSlope result = adapter.scanColumnSlope(0, 0).orElseThrow();
        assertEquals(0, result.surfaceY());
        assertEquals(2_147_483_647.5, result.slopeGradient(), 1e-6);
    }
}
