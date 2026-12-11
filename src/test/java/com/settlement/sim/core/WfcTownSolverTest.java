package com.settlement.sim.core;

import com.settlement.sim.core.town.SettlementStage;
import com.settlement.sim.core.town.WfcModule;
import com.settlement.sim.core.town.WfcTownGrid;
import com.settlement.sim.core.town.WfcTownSolver;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WfcTownSolverTest {

    @Test
    @DisplayName("solved WFC grids satisfy all 4-neighbor socket invariants across every stage")
    void allStagesSatisfySocketCompatibility() {
        for (SettlementStage stage : SettlementStage.values()) {
            int dim = WfcTownSolver.gridSizeForStage(stage);
            WfcTownGrid grid = WfcTownSolver.solve(dim, dim, stage, 12345L);
            assertEquals(stage, grid.stage());
            assertEquals(WfcModule.centerpieceFor(stage), grid.moduleAt(grid.centerX(), grid.centerZ()));

            for (int gz = 0; gz < grid.depth(); gz++) {
                for (int gx = 0; gx < grid.width(); gx++) {
                    WfcModule current = grid.moduleAt(gx, gz);
                    if (gx + 1 < grid.width()) {
                        assertTrue(current.socket().compatibleWith(grid.moduleAt(gx + 1, gz).socket()));
                    }
                    if (gz + 1 < grid.depth()) {
                        assertTrue(current.socket().compatibleWith(grid.moduleAt(gx, gz + 1).socket()));
                    }
                }
            }
        }
    }

    @Test
    @DisplayName("hamlet outpost starts compact (3x3 = 15x15) with campfire plaza, wool tents, supply cache, and paths")
    void hamletOutpostHasTentsAndSupplyCache() {
        int dim = WfcTownSolver.gridSizeForStage(SettlementStage.HAMLET);
        assertEquals(3, dim);
        WfcTownGrid hamlet = WfcTownSolver.solve(dim, dim, SettlementStage.HAMLET, 99L);
        assertEquals(WfcModule.CAMPFIRE_PLAZA, hamlet.moduleAt(1, 1));
        assertTrue(hamlet.countOf(WfcModule.WOOL_TENT) >= 1);
        assertTrue(hamlet.countOf(WfcModule.SUPPLY_CACHE) >= 1);
        assertEquals(WfcModule.OUTPOST_PATH, hamlet.moduleAt(1, 0));
        assertEquals(WfcModule.OUTPOST_PATH, hamlet.moduleAt(1, 2));
        assertEquals(WfcModule.OUTPOST_PATH, hamlet.moduleAt(0, 1));
        assertEquals(WfcModule.OUTPOST_PATH, hamlet.moduleAt(2, 1));
    }

    @Test
    @DisplayName("evolve expands concentrically (3->5->7->9->11) from wool-tent outpost to 3x3-cathedral stone city")
    void evolveExpandsConcentricallyToCathedralCity() {
        WfcTownGrid hamlet = WfcTownSolver.solve(3, 3, SettlementStage.HAMLET, 777L);
        WfcTownGrid village = WfcTownSolver.evolve(hamlet, SettlementStage.VILLAGE);
        WfcTownGrid town = WfcTownSolver.evolve(village, SettlementStage.TOWN);
        WfcTownGrid city = WfcTownSolver.evolve(town, SettlementStage.CITY);
        WfcTownGrid region = WfcTownSolver.evolve(city, SettlementStage.REGION);

        assertEquals(3, hamlet.width());
        assertEquals(5, village.width());
        assertEquals(7, town.width());
        assertEquals(9, city.width());
        assertEquals(11, region.width());

        assertEquals(WfcModule.WELL_PLAZA, village.moduleAt(village.centerX(), village.centerZ()));
        assertEquals(WfcModule.MARKET_SQUARE, town.moduleAt(town.centerX(), town.centerZ()));
        assertEquals(WfcModule.CATHEDRAL_NAVE, city.moduleAt(city.centerX(), city.centerZ()));
        assertEquals(8, city.countOf(WfcModule.CATHEDRAL_WING), "CITY must form a full 3x3 Gothic Cathedral complex");
        assertTrue(city.countOf(WfcModule.CITADEL_WALL) >= 16, "CITY must have crenellated perimeter walls");
        assertTrue(city.countOf(WfcModule.STONE_MANOR) >= 1);
        assertTrue(town.countOf(WfcModule.SMITHY_WORKSHOP) >= 1);
        assertTrue(town.countOf(WfcModule.BAKERY_TAVERN) >= 1);
        assertTrue(town.countOf(WfcModule.GUILDHALL) >= 1);
    }

    @Test
    @DisplayName("water parcels automatically receive timber/stone bridges on roads and riverside docks elsewhere")
    void waterParcelsGenerateBridgesAndDocks() {
        int dim = 7;
        boolean[] waterMask = new boolean[dim * dim];
        // Place a river running North-South along column gx = 5
        for (int gz = 0; gz < dim; gz++) {
            waterMask[gz * dim + 5] = true;
        }
        WfcTownGrid town = WfcTownSolver.solve(dim, dim, SettlementStage.TOWN, 55L, waterMask);
        assertEquals(WfcModule.BRIDGE_STONE, town.moduleAt(5, 3), "Cardinal avenue crossing river must be a stone bridge");
        assertEquals(WfcModule.RIVERSIDE_DOCK, town.moduleAt(5, 1), "Off-road river parcel must be a riverside dock");

        boolean[] villageWater = new boolean[5 * 5];
        for (int gz = 0; gz < 5; gz++) {
            villageWater[gz * 5 + 3] = true;
        }
        WfcTownGrid village = WfcTownSolver.solve(5, 5, SettlementStage.VILLAGE, 55L, villageWater);
        assertEquals(WfcModule.BRIDGE_TIMBER, village.moduleAt(3, 2), "Village road crossing river must be a timber bridge");
    }

    @Test
    @DisplayName("solver rejects invalid dimensions, null stages, mismatched water masks, and downgrades")
    void validation() {
        assertThrows(IllegalArgumentException.class, () -> WfcTownSolver.solve(2, 5, SettlementStage.HAMLET, 1L));
        assertThrows(IllegalArgumentException.class, () -> WfcTownSolver.solve(5, 5, null, 1L));
        assertThrows(IllegalArgumentException.class, () -> WfcTownSolver.solve(5, 5, SettlementStage.HAMLET, 1L, new boolean[3]));
        WfcTownGrid city = WfcTownSolver.solve(9, 9, SettlementStage.CITY, 1L);
        assertThrows(IllegalArgumentException.class, () -> WfcTownSolver.evolve(city, SettlementStage.HAMLET));
    }
}
