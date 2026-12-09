package com.settlement.sim.core;

import com.settlement.sim.core.agent.PathfindingScheduler;
import com.settlement.sim.core.agent.TickThrottle;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ScaleThrottleTest {

    @Test
    @DisplayName("x/n interval scales with population")
    void intervalScaling() {
        assertEquals(1, TickThrottle.intervalFor(0, 10));
        assertEquals(1, TickThrottle.intervalFor(1, 10));
        assertEquals(1, TickThrottle.intervalFor(10, 10));
        assertEquals(2, TickThrottle.intervalFor(11, 10));
        assertEquals(10, TickThrottle.intervalFor(100, 10));
        assertEquals(10, TickThrottle.defaultInterval(100));
    }

    @Test
    @DisplayName("every agent runs exactly once per interval")
    void everyAgentRunsOncePerInterval() {
        TickThrottle throttle = new TickThrottle(100, 10);
        assertEquals(10, throttle.interval());

        Set<Integer> seen = new HashSet<>();
        for (long tick = 0; tick < throttle.interval(); tick++) {
            for (int agent = 0; agent < throttle.interval(); agent++) {
                if (throttle.shouldTick(tick, agent)) {
                    seen.add(agent);
                }
            }
        }
        assertEquals(Set.of(0, 1, 2, 3, 4, 5, 6, 7, 8, 9), seen);
        assertTrue(throttle.shouldTick(20, 0));
        assertFalse(throttle.shouldTick(20, 1));
    }

    @Test
    @DisplayName("throttle handles extreme population and Long.MAX_VALUE gameTime without overflow")
    void extremeTickAndPopulationNoOverflow() {
        int interval = TickThrottle.intervalFor(Integer.MAX_VALUE, 10);
        assertTrue(interval > 0);
        TickThrottle throttle = new TickThrottle(100, 10);
        // Does not throw or wrap negative
        throttle.shouldTick(Long.MAX_VALUE, 5);
    }

    @Test
    @DisplayName("throttle argument validation")
    void throttleValidation() {
        assertThrows(IllegalArgumentException.class, () -> new TickThrottle(-1, 10));
        assertThrows(IllegalArgumentException.class, () -> new TickThrottle(10, 0));
        TickThrottle throttle = new TickThrottle(10, 10);
        assertThrows(IllegalArgumentException.class, () -> throttle.shouldTick(-1, 0));
        assertThrows(IllegalArgumentException.class, () -> throttle.shouldTick(0, -1));
    }

    @Test
    @DisplayName("pathfinding completes every coarse pass before any fine pass")
    void coarseBeforeFine() {
        PathfindingScheduler scheduler = new PathfindingScheduler(2);
        UUID agent = UUID.randomUUID();
        scheduler.submit(new PathfindingScheduler.PathRequest(agent, new IntPos(0, 0, 0), new IntPos(1, 0, 0), 1));
        scheduler.submit(new PathfindingScheduler.PathRequest(agent, new IntPos(0, 0, 0), new IntPos(2, 0, 0), 3));
        scheduler.submit(new PathfindingScheduler.PathRequest(agent, new IntPos(0, 0, 0), new IntPos(3, 0, 0), 2));
        assertEquals(3, scheduler.pending());

        List<PathfindingScheduler.Scheduled> first = scheduler.tick();
        assertEquals(2, first.size());
        assertTrue(first.stream().allMatch(work -> work.phase() == PathfindingScheduler.PathPhase.COARSE));
        assertEquals(3, first.get(0).request().priority());
        assertEquals(2, first.get(1).request().priority());

        List<PathfindingScheduler.Scheduled> second = scheduler.tick();
        assertEquals(1, second.size());
        assertEquals(PathfindingScheduler.PathPhase.COARSE, second.get(0).phase());
        assertEquals(1, second.get(0).request().priority());

        List<PathfindingScheduler.Scheduled> third = scheduler.tick();
        assertEquals(2, third.size());
        assertTrue(third.stream().allMatch(work -> work.phase() == PathfindingScheduler.PathPhase.FINE));

        List<PathfindingScheduler.Scheduled> fourth = scheduler.tick();
        assertEquals(1, fourth.size());
        assertEquals(PathfindingScheduler.PathPhase.FINE, fourth.get(0).phase());
        assertTrue(scheduler.isIdle());
    }

    @Test
    @DisplayName("pathfinding scheduler validation")
    void schedulerValidation() {
        assertThrows(IllegalArgumentException.class, () -> new PathfindingScheduler(0));
        PathfindingScheduler scheduler = new PathfindingScheduler(1);
        assertThrows(IllegalArgumentException.class, () -> scheduler.submit(null));
        assertThrows(NullPointerException.class, () -> new PathfindingScheduler.PathRequest(
                null, new IntPos(0, 0, 0), new IntPos(1, 0, 0), 1));
    }
}
