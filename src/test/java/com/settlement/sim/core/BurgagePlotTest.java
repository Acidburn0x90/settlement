package com.settlement.sim.core;

import com.settlement.sim.core.town.BurgageCycle;
import com.settlement.sim.core.town.Household;
import com.settlement.sim.core.town.Plot;
import com.settlement.sim.core.town.PlotZone;
import com.settlement.sim.core.town.SoilYield;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BurgagePlotTest {

    private static Plot plot(int area, PlotZone zone, double fertility, double slope) {
        return new Plot(UUID.randomUUID(), 0, 0, area, zone, fertility, slope);
    }

    @Test
    @DisplayName("burgage cycle advances INSTITUTIVE -> REPLETIVE -> CLIMAX -> FALLOW -> INSTITUTIVE")
    void burgageCycleTransitions() {
        Plot p = plot(64, PlotZone.EXTENSION_YARD, 1.0, 0.0);
        assertEquals(BurgageCycle.INSTITUTIVE, p.getCycle());

        assertEquals(BurgageCycle.REPLETIVE, p.advanceShift(0.5));
        assertEquals(BurgageCycle.CLIMAX, p.advanceShift(0.9));
        assertEquals(BurgageCycle.FALLOW, p.advanceShift(0.2));

        BurgageCycle result = p.getCycle();
        for (int i = 0; i < BurgageCycle.FALLOW_RECOVERY_SHIFTS; i++) {
            result = p.advanceShift(0.2);
        }
        assertEquals(BurgageCycle.INSTITUTIVE, result);
        assertEquals(0.5, p.outputMultiplier(), 1e-9, "re-instituted plot starts at the institutive output factor");
    }

    @Test
    @DisplayName("soil yield decreases with slope and increases with fertility")
    void soilYieldCurves() {
        double flat = SoilYield.multiplier(1.0, 0.0, BurgageCycle.CLIMAX, 0);
        double steep = SoilYield.multiplier(1.0, 4.0, BurgageCycle.CLIMAX, 0);
        double poor = SoilYield.multiplier(0.4, 0.0, BurgageCycle.CLIMAX, 0);

        assertEquals(1.0, flat, 1e-9);
        assertTrue(steep < flat);
        assertTrue(poor < flat);

        double exhaustedFallow = SoilYield.multiplier(1.0, 0.0, BurgageCycle.FALLOW, 0);
        double recoveredFallow = SoilYield.multiplier(1.0, 0.0, BurgageCycle.FALLOW, BurgageCycle.FALLOW_RECOVERY_SHIFTS);
        assertTrue(recoveredFallow > exhaustedFallow);
    }

    @Test
    @DisplayName("plot geometry saturates only for sufficiently large extension yards")
    void plotGeometry() {
        Plot dwelling = plot(100, PlotZone.DWELLING, 1.0, 0.0);
        Plot yard = plot(100, PlotZone.EXTENSION_YARD, 1.0, 0.0);
        Plot smallYard = plot(16, PlotZone.EXTENSION_YARD, 1.0, 0.0);

        assertEquals(15.0, dwelling.arableArea(), 1e-9);
        assertTrue(dwelling.outputMultiplier() < yard.outputMultiplier());
        assertEquals(1.0, yard.geometryFactor(), 1e-9);
        assertEquals(0.25, smallYard.geometryFactor(), 1e-9);
    }

    @Test
    @DisplayName("harvest exhaustion lowers and fallow recovery restores soil fertility")
    void soilNutrientDynamics() {
        Plot p = plot(64, PlotZone.EXTENSION_YARD, 0.8, 0.0);
        p.applyHarvestExhaustion(0.3);
        assertEquals(0.5, p.getSoilFertility(), 1e-9);
        p.applyFallowRecovery(0.25);
        assertEquals(0.75, p.getSoilFertility(), 1e-9);
        p.applyHarvestExhaustion(5.0);
        assertEquals(0.0, p.getSoilFertility(), 1e-9);
    }

    @Test
    @DisplayName("households inherit and detach their plot output multiplier")
    void householdPlotIntegration() {
        Household household = new Household(UUID.randomUUID(), 2, 1);
        assertEquals(1.0, household.effectiveOutputMultiplier(), 1e-9);
        assertTrue(household.getPlot().isEmpty());

        Plot p = plot(64, PlotZone.EXTENSION_YARD, 1.0, 0.0);
        household.attachPlot(p);
        assertEquals(p.outputMultiplier(), household.effectiveOutputMultiplier(), 1e-9);
        assertEquals(32L, household.applyPlotYield(64L));

        household.detachPlot();
        assertEquals(1.0, household.effectiveOutputMultiplier(), 1e-9);
        assertThrows(IllegalArgumentException.class, () -> household.attachPlot(null));
    }

    @Test
    @DisplayName("MalthusianBalance scales worker harvest by attached plot yield")
    void malthusianBalanceRespectsPlotYield() {
        Household landless = new Household(UUID.randomUUID(), 2, 0, 100L, 20L);
        Household plotted = new Household(UUID.randomUUID(), 2, 0, 100L, 20L);
        plotted.attachPlot(plot(16, PlotZone.EXTENSION_YARD, 0.5, 0.0));

        com.settlement.sim.core.town.MalthusianBalance.tickShift(
                new com.settlement.sim.core.world.SimClock(),
                List.of(landless),
                new com.settlement.sim.core.town.Stockpile(10_000),
                42L
        );
        com.settlement.sim.core.town.MalthusianBalance.tickShift(
                new com.settlement.sim.core.world.SimClock(),
                List.of(plotted),
                new com.settlement.sim.core.town.Stockpile(10_000),
                42L
        );
        assertTrue(landless.getDomesticCalories() > plotted.getDomesticCalories());
    }

    @Test
    @DisplayName("plot and yield argument validation")
    void validation() {
        assertThrows(IllegalArgumentException.class, () -> plot(0, PlotZone.DWELLING, 1.0, 0.0));
        assertThrows(IllegalArgumentException.class, () -> plot(10, null, 1.0, 0.0));
        assertThrows(IllegalArgumentException.class, () -> plot(10, PlotZone.DWELLING, 1.1, 0.0));
        assertThrows(IllegalArgumentException.class, () -> plot(10, PlotZone.DWELLING, 1.0, -0.1));
        assertThrows(IllegalArgumentException.class, () -> plot(10, PlotZone.DWELLING, 1.0, 0.0).advanceShift(1.1));
        assertThrows(IllegalArgumentException.class, () -> SoilYield.multiplier(1.0, 0.0, null, 0));
        assertThrows(IllegalArgumentException.class, () -> SoilYield.apply(-1L, 1.0));
        assertThrows(IllegalArgumentException.class, () -> SoilYield.apply(1L, Double.NaN));
    }
}
