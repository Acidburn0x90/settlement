package com.settlement.sim.core;

import com.settlement.sim.core.town.ColumnSlope;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class ColumnSlopeTest {

    @Test
    @DisplayName("ColumnSlope accepts negative, zero, and positive surfaceY with finite non-negative gradient")
    void acceptsValidSurfaceYAndSlopeGradient() {
        ColumnSlope belowZero = new ColumnSlope(-64, 0.0);
        ColumnSlope seaLevel = new ColumnSlope(63, 1.25);
        ColumnSlope zeroElevation = new ColumnSlope(0, 0.5);

        assertEquals(-64, belowZero.surfaceY());
        assertEquals(0.0, belowZero.slopeGradient(), 1e-9);
        assertEquals(63, seaLevel.surfaceY());
        assertEquals(1.25, seaLevel.slopeGradient(), 1e-9);
        assertEquals(0, zeroElevation.surfaceY());
        assertEquals(0.5, zeroElevation.slopeGradient(), 1e-9);
    }

    @Test
    @DisplayName("ColumnSlope rejects negative, NaN, and infinite slopeGradient values")
    void rejectsInvalidSlopeGradients() {
        assertThrows(IllegalArgumentException.class, () -> new ColumnSlope(64, -0.001));
        assertThrows(IllegalArgumentException.class, () -> new ColumnSlope(64, Double.NaN));
        assertThrows(IllegalArgumentException.class, () -> new ColumnSlope(64, Double.POSITIVE_INFINITY));
        assertThrows(IllegalArgumentException.class, () -> new ColumnSlope(64, Double.NEGATIVE_INFINITY));
    }
}
