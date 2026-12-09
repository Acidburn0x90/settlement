package com.settlement.sim.core.agent;

import com.settlement.sim.core.IntPos;

/**
 * Progress watchdog that detects a builder or pathfinder that stops making spatial progress.
 * <p>
 * Pure-Java domain model with zero Minecraft dependencies.
 */
public final class StuckWatchdog {

    /** Default number of ticks without movement before an agent is considered stuck. */
    public static final int DEFAULT_TIMEOUT_TICKS = 200;

    /** Watchdog state for the current tick. */
    public enum State {
        /** Agent moved or timeout has not elapsed. */
        PROGRESSING,
        /** Agent has not moved for longer than the timeout. */
        STUCK
    }

    private final int timeoutTicks;
    private long lastProgressTick;
    private IntPos lastPosition;

    /**
     * Creates a watchdog primed at {@code startTick} and {@code startPosition}.
     *
     * @param timeoutTicks  ticks without movement before declaring stuck ({@code > 0})
     * @param startTick     initial game tick ({@code >= 0})
     * @param startPosition initial agent position
     * @throws IllegalArgumentException if any argument is invalid
     */
    public StuckWatchdog(int timeoutTicks, long startTick, IntPos startPosition) {
        if (timeoutTicks <= 0) {
            throw new IllegalArgumentException("timeoutTicks must be > 0");
        }
        if (startTick < 0) {
            throw new IllegalArgumentException("startTick must be >= 0");
        }
        if (startPosition == null) {
            throw new IllegalArgumentException("startPosition must not be null");
        }
        this.timeoutTicks = timeoutTicks;
        this.lastProgressTick = startTick;
        this.lastPosition = startPosition;
    }

    /**
     * Feeds the current agent state into the watchdog.
     *
     * @param nowTick  current game tick ({@code >= lastProgressTick})
     * @param position current agent position
     * @return {@link State#PROGRESSING} or {@link State#STUCK}
     * @throws IllegalArgumentException if {@code nowTick} is negative or {@code position} is {@code null}
     */
    public State update(long nowTick, IntPos position) {
        if (nowTick < 0) {
            throw new IllegalArgumentException("nowTick must be >= 0");
        }
        if (position == null) {
            throw new IllegalArgumentException("position must not be null");
        }
        if (!position.equals(this.lastPosition)) {
            recordProgress(nowTick, position);
            return State.PROGRESSING;
        }
        return this.ticksSinceProgress(nowTick) > this.timeoutTicks ? State.STUCK : State.PROGRESSING;
    }

    /**
     * Records acknowledged progress, resetting the timeout window.
     *
     * @param nowTick  current game tick ({@code >= 0})
     * @param position new agent position
     */
    public void recordProgress(long nowTick, IntPos position) {
        if (nowTick < 0) {
            throw new IllegalArgumentException("nowTick must be >= 0");
        }
        if (position == null) {
            throw new IllegalArgumentException("position must not be null");
        }
        this.lastProgressTick = nowTick;
        this.lastPosition = position;
    }

    /**
     * Returns elapsed ticks since the last acknowledged progress. Ticks before the last
     * progress tick are clamped to zero.
     *
     * @param nowTick current game tick
     * @return elapsed ticks ({@code >= 0})
     */
    public long ticksSinceProgress(long nowTick) {
        return Math.max(0L, nowTick - this.lastProgressTick);
    }

    /** @return configured timeout in ticks */
    public int getTimeoutTicks() {
        return this.timeoutTicks;
    }

    /** @return position recorded at the last acknowledged progress */
    public IntPos getLastPosition() {
        return this.lastPosition;
    }
}
