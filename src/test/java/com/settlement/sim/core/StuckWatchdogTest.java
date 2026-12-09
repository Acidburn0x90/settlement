package com.settlement.sim.core;

import com.settlement.sim.core.agent.StuckWatchdog;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class StuckWatchdogTest {

    @Test
    @DisplayName("movement keeps the watchdog progressing")
    void movementResetsTimeout() {
        StuckWatchdog watchdog = new StuckWatchdog(10, 0, new IntPos(0, 0, 0));
        assertEquals(StuckWatchdog.State.PROGRESSING, watchdog.update(5, new IntPos(1, 0, 0)));
        assertEquals(StuckWatchdog.State.PROGRESSING, watchdog.update(15, new IntPos(2, 0, 0)));
        assertEquals(0L, watchdog.ticksSinceProgress(15));
    }

    @Test
    @DisplayName("no movement past the timeout reports STUCK")
    void stationaryTimesOut() {
        StuckWatchdog watchdog = new StuckWatchdog(10, 0, new IntPos(0, 0, 0));
        assertEquals(StuckWatchdog.State.PROGRESSING, watchdog.update(10, new IntPos(0, 0, 0)));
        assertEquals(StuckWatchdog.State.STUCK, watchdog.update(11, new IntPos(0, 0, 0)));
        assertEquals(11L, watchdog.ticksSinceProgress(11));
    }

    @Test
    @DisplayName("explicit progress acknowledgement resets the window")
    void recordProgress() {
        StuckWatchdog watchdog = new StuckWatchdog(10, 0, new IntPos(0, 0, 0));
        assertEquals(StuckWatchdog.State.STUCK, watchdog.update(20, new IntPos(0, 0, 0)));
        watchdog.recordProgress(20, new IntPos(0, 0, 0));
        assertEquals(StuckWatchdog.State.PROGRESSING, watchdog.update(21, new IntPos(0, 0, 0)));
    }

    @Test
    @DisplayName("ticks before the last progress tick clamp to zero")
    void clockSkewClamps() {
        StuckWatchdog watchdog = new StuckWatchdog(10, 50, new IntPos(0, 0, 0));
        assertEquals(0L, watchdog.ticksSinceProgress(40));
    }

    @Test
    @DisplayName("watchdog argument validation")
    void validation() {
        assertThrows(IllegalArgumentException.class, () -> new StuckWatchdog(0, 0, new IntPos(0, 0, 0)));
        assertThrows(IllegalArgumentException.class, () -> new StuckWatchdog(10, -1, new IntPos(0, 0, 0)));
        assertThrows(IllegalArgumentException.class, () -> new StuckWatchdog(10, 0, null));
        StuckWatchdog watchdog = new StuckWatchdog(10, 0, new IntPos(0, 0, 0));
        assertThrows(IllegalArgumentException.class, () -> watchdog.update(-1, new IntPos(0, 0, 0)));
        assertThrows(IllegalArgumentException.class, () -> watchdog.update(1, null));
    }
}
