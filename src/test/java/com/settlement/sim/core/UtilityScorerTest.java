package com.settlement.sim.core;

import com.settlement.sim.core.agent.UtilityAction;
import com.settlement.sim.core.agent.UtilityContext;
import com.settlement.sim.core.agent.UtilityScorer;
import com.settlement.sim.core.world.Season;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class UtilityScorerTest {

    private static UtilityContext context(int hunger, int food, int crops, long granary, long free, long harvest, Season season) {
        return new UtilityContext(hunger, food, crops, granary, free, harvest, season);
    }

    @Test
    @DisplayName("starving villager with food eats before working")
    void emergencyEatWins() {
        UtilityContext ctx = context(2, 3, 20, 500, 500, 0, Season.SUMMER);
        assertEquals(UtilityAction.EAT, UtilityScorer.choose(ctx).orElseThrow());
        assertEquals(UtilityScorer.EMERGENCY_EAT_UTILITY, UtilityScorer.score(ctx, UtilityAction.EAT), 1e-9);
    }

    @Test
    @DisplayName("well-fed villager tends ripe summer crops")
    void tendingBeatsEatingWhenFull() {
        UtilityContext ctx = context(20, 3, 10, 500, 500, 0, Season.SUMMER);
        assertEquals(UtilityAction.TEND_CROP, UtilityScorer.choose(ctx).orElseThrow());
    }

    @Test
    @DisplayName("winter disables crop tending")
    void winterDisablesTending() {
        assertEquals(0.0, UtilityScorer.score(context(20, 0, 20, 0, 0, 5, Season.WINTER), UtilityAction.TEND_CROP), 1e-9);
        assertEquals(UtilityAction.STORE_HARVEST,
                UtilityScorer.choose(context(20, 0, 20, 0, 500, 5, Season.WINTER)).orElseThrow());
    }

    @Test
    @DisplayName("full granary removes storage utility")
    void fullGranaryBlocksStorage() {
        UtilityContext ctx = context(20, 10, 0, 500, 0, 16, Season.SUMMER);
        assertEquals(0.0, UtilityScorer.score(ctx, UtilityAction.STORE_HARVEST), 1e-9);
        // Eating still has value only below full hunger; at full hunger nothing is worth doing
        assertTrue(UtilityScorer.choose(ctx).isEmpty());
    }

    @Test
    @DisplayName("no signals yields no action")
    void idleWhenNothingToDo() {
        assertTrue(UtilityScorer.choose(context(20, 0, 0, 0, 0, 0, Season.SPRING)).isEmpty());
    }

    @Test
    @DisplayName("scores are deterministic and bounded")
    void scoresAreBoundedAndDeterministic() {
        UtilityContext ctx = context(0, 5, 8, 100, 100, 16, Season.AUTUMN);
        var first = UtilityScorer.scoreAll(ctx);
        var second = UtilityScorer.scoreAll(ctx);
        assertEquals(first, second);
        for (double score : first.values()) {
            assertTrue(Double.isFinite(score) && score >= 0.0);
        }
    }

    @Test
    @DisplayName("context validates hunger range, negatives, and season")
    void contextValidation() {
        assertThrows(IllegalArgumentException.class, () -> context(21, 0, 0, 0, 0, 0, Season.SPRING));
        assertThrows(IllegalArgumentException.class, () -> context(-1, 0, 0, 0, 0, 0, Season.SPRING));
        assertThrows(IllegalArgumentException.class, () -> context(10, -1, 0, 0, 0, 0, Season.SPRING));
        assertThrows(IllegalArgumentException.class, () -> context(10, 0, 0, 0, 0, 0, null));
    }
}
