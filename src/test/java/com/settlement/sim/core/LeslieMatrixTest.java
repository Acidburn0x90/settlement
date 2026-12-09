package com.settlement.sim.core;

import com.settlement.sim.core.town.DemographicCohorts;
import com.settlement.sim.core.town.LeslieMatrix;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LeslieMatrixTest {

    private static LeslieMatrix twoCohort() {
        return new LeslieMatrix(new double[]{0.0, 2.0}, new double[]{0.5, 0.5});
    }

    @Test
    @DisplayName("one projection applies fertility and survival exactly")
    void projection() {
        double[] next = twoCohort().project(new double[]{10, 10});
        assertArrayEquals(new double[]{20, 10}, next, 1e-9);
    }

    @Test
    @DisplayName("dominant eigenvalue matches the analytic growth rate")
    void growthRate() {
        // lambda^2 - 0.5*lambda - 1 = 0 -> lambda = (0.5 + sqrt(4.25))/2
        double expected = (0.5 + Math.sqrt(4.25)) / 2.0;
        assertEquals(expected, twoCohort().growthRate(), 1e-6);
    }

    @Test
    @DisplayName("stable distribution matches the analytic eigenvector")
    void stableDistribution() {
        double[] stable = twoCohort().stableDistribution();
        double lambda = twoCohort().growthRate();
        assertEquals(1.0, stable[0] + stable[1], 1e-9);
        assertEquals(lambda / 2.0, stable[1] / stable[0], 1e-6);
    }

    @Test
    @DisplayName("zero fertility and survival yields extinction")
    void extinction() {
        LeslieMatrix extinct = new LeslieMatrix(new double[]{0.0, 0.0}, new double[]{0.0, 0.0});
        assertEquals(0.0, extinct.growthRate(), 1e-9);
        assertArrayEquals(new double[]{0.0, 0.0}, extinct.project(new double[]{5, 5}), 1e-9);
    }

    @Test
    @DisplayName("default demographic cohorts project a growing population")
    void defaultCohorts() {
        DemographicCohorts cohorts = new DemographicCohorts(50, 40, 30, 10);
        assertEquals(130, cohorts.total());
        DemographicCohorts next = cohorts.project();
        assertTrue(next.total() > 0);
        assertTrue(DemographicCohorts.defaultMatrix().growthRate() > 0.0);
    }

    @Test
    @DisplayName("single-cohort Leslie matrix applies survival retention and cohorts guard int overflow")
    void singleCohortAndOverflowGuard() {
        LeslieMatrix single = new LeslieMatrix(new double[]{0.5}, new double[]{0.25});
        double[] next = single.project(new double[]{10.0});
        assertArrayEquals(new double[]{7.5}, next, 1e-9);

        DemographicCohorts huge = new DemographicCohorts(Integer.MAX_VALUE, Integer.MAX_VALUE, Integer.MAX_VALUE, 0);
        assertThrows(ArithmeticException.class, huge::project);
    }

    @Test
    @DisplayName("matrix and cohort argument validation")
    void validation() {
        assertThrows(IllegalArgumentException.class, () -> new LeslieMatrix(null, new double[]{1.0}));
        assertThrows(IllegalArgumentException.class, () -> new LeslieMatrix(new double[]{}, new double[]{}));
        assertThrows(IllegalArgumentException.class, () -> new LeslieMatrix(new double[]{1.0}, new double[]{1.0, 2.0}));
        assertThrows(IllegalArgumentException.class, () -> new LeslieMatrix(new double[]{-1.0}, new double[]{1.0}));
        assertThrows(IllegalArgumentException.class, () -> twoCohort().project(new double[]{1.0}));
        assertThrows(IllegalArgumentException.class, () -> twoCohort().project(null));
        assertThrows(IllegalArgumentException.class, () -> new DemographicCohorts(-1, 0, 0, 0));
    }
}
