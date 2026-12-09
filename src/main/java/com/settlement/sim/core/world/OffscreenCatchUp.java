package com.settlement.sim.core.world;

import com.settlement.sim.core.SimulationConstants;
import com.settlement.sim.core.town.MalthusianBalance.BalanceOutcome;
import com.settlement.sim.core.town.Settlement;

/**
 * Elapsed-time offscreen catch-up math for settlements in unloaded chunks.
 * <p>
 * Converts a wall-clock tick delta into whole economic shifts, caps the work at
 * {@link SimulationConstants#MAX_CATCHUP_SHIFTS}, and applies the result through the usual
 * Malthusian loop.
 * <p>
 * Pure-Java domain model with zero Minecraft dependencies.
 */
public final class OffscreenCatchUp {

    private OffscreenCatchUp() {
    }

    /**
     * Immutable catch-up plan.
     *
     * @param elapsedTicks   non-negative tick delta
     * @param elapsedShifts  whole shifts represented by the delta
     * @param simulatedShifts shifts actually simulated after capping
     * @param capped         {@code true} when the cap reduced simulated work
     */
    public record Plan(long elapsedTicks, long elapsedShifts, long simulatedShifts, boolean capped) {
        /** Validates invariants. */
        public Plan {
            if (elapsedTicks < 0 || elapsedShifts < 0 || simulatedShifts < 0 || simulatedShifts > elapsedShifts) {
                throw new IllegalArgumentException("invalid catch-up plan");
            }
        }
    }

    /**
     * Catch-up plan plus the resulting balance outcome.
     *
     * @param plan    computed plan
     * @param outcome final balance outcome
     */
    public record Result(Plan plan, BalanceOutcome outcome) {
        /** Validates fields. */
        public Result {
            if (plan == null || outcome == null) {
                throw new IllegalArgumentException("plan and outcome must not be null");
            }
        }
    }

    /**
     * Computes a catch-up plan from a persisted {@code lastSimulatedTick} and the current tick.
     *
     * @param lastSimulatedTick last persisted simulation tick ({@code >= 0})
     * @param nowTick           current game tick ({@code >= 0})
     * @param ticksPerShift     ticks per economic shift ({@code > 0})
     * @param maxShifts         maximum shifts to simulate ({@code >= 0})
     * @return immutable {@link Plan}
     * @throws IllegalArgumentException if arguments are invalid
     */
    public static Plan plan(long lastSimulatedTick, long nowTick, int ticksPerShift, long maxShifts) {
        if (lastSimulatedTick < 0 || nowTick < 0) {
            throw new IllegalArgumentException("ticks must be >= 0");
        }
        if (ticksPerShift <= 0) {
            throw new IllegalArgumentException("ticksPerShift must be > 0");
        }
        if (maxShifts < 0) {
            throw new IllegalArgumentException("maxShifts must be >= 0");
        }
        long elapsedTicks = Math.max(0L, nowTick - lastSimulatedTick);
        long elapsedShifts = elapsedTicks / ticksPerShift;
        long simulated = Math.min(elapsedShifts, maxShifts);
        return new Plan(elapsedTicks, elapsedShifts, simulated, elapsedShifts > maxShifts);
    }

    /**
     * Plans and applies catch-up to a settlement using the default shift length and cap.
     *
     * @param settlement        settlement to advance
     * @param lastSimulatedTick last persisted tick
     * @param nowTick           current game tick
     * @return immutable {@link Result}
     */
    public static Result apply(Settlement settlement, long lastSimulatedTick, long nowTick) {
        if (settlement == null) {
            throw new IllegalArgumentException("settlement must not be null");
        }
        Plan plan = plan(
                lastSimulatedTick,
                nowTick,
                SimulationConstants.TICKS_PER_SHIFT,
                SimulationConstants.MAX_CATCHUP_SHIFTS
        );
        BalanceOutcome outcome = settlement.catchUpShifts(plan.simulatedShifts());
        return new Result(plan, outcome);
    }

    /**
     * Computes the next persisted simulation watermark after applying {@code plan}.
     * <p>
     * Preserves sub-shift tick remainders when uncapped so steady chunk-load polling never drops
     * elapsed partial shifts, while advancing to {@code nowTick} when capped so excess shifts
     * are not re-evaluated on subsequent ticks.
     *
     * @param lastSimulatedTick previous watermark ({@code >= 0})
     * @param nowTick           current game tick ({@code >= 0})
     * @param plan              evaluated catch-up plan
     * @param ticksPerShift     ticks per shift ({@code > 0})
     * @return updated non-negative watermark tick
     * @throws IllegalArgumentException if any argument is invalid
     */
    public static long nextWatermark(long lastSimulatedTick, long nowTick, Plan plan, int ticksPerShift) {
        if (lastSimulatedTick < 0 || nowTick < 0) {
            throw new IllegalArgumentException("ticks must be >= 0");
        }
        if (plan == null) {
            throw new IllegalArgumentException("plan must not be null");
        }
        if (ticksPerShift <= 0) {
            throw new IllegalArgumentException("ticksPerShift must be > 0");
        }
        if (plan.simulatedShifts() == 0L) {
            return lastSimulatedTick;
        }
        if (plan.capped()) {
            return Math.max(lastSimulatedTick, nowTick);
        }
        return Math.addExact(lastSimulatedTick, Math.multiplyExact(plan.simulatedShifts(), (long) ticksPerShift));
    }

    /**
     * Returns the shift index that a tick belongs to.
     *
     * @param tick          game tick ({@code >= 0})
     * @param ticksPerShift ticks per shift ({@code > 0})
     * @return shift index
     */
    public static long shiftAt(long tick, int ticksPerShift) {
        if (tick < 0) {
            throw new IllegalArgumentException("tick must be >= 0");
        }
        if (ticksPerShift <= 0) {
            throw new IllegalArgumentException("ticksPerShift must be > 0");
        }
        return tick / ticksPerShift;
    }
}
