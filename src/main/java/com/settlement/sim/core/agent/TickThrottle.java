package com.settlement.sim.core.agent;

import com.settlement.sim.core.SimulationConstants;

/**
 * Population-scaled {@code x/n} tick throttling for villager utility scoring.
 * <p>
 * A settlement of {@code population} agents with {@code agentsPerTick} parallel slots runs its
 * scorer every {@code ceil(population / agentsPerTick)} ticks, and agent {@code i} is assigned
 * to the slot {@code i mod interval}. This bounds per-tick AI work while guaranteeing every
 * agent is scored once per interval.
 * <p>
 * Pure-Java domain model with zero Minecraft dependencies.
 */
public final class TickThrottle {

    /** Minimum interval so the scorer still runs every tick for tiny settlements. */
    public static final int MIN_INTERVAL_TICKS = 1;

    private final int population;
    private final int agentsPerTick;
    private final int interval;

    /**
     * Creates a throttle.
     *
     * @param population    total agents to schedule ({@code >= 0})
     * @param agentsPerTick maximum agents scored per tick ({@code > 0})
     * @throws IllegalArgumentException if arguments are invalid
     */
    public TickThrottle(int population, int agentsPerTick) {
        if (population < 0) {
            throw new IllegalArgumentException("population must be >= 0");
        }
        if (agentsPerTick <= 0) {
            throw new IllegalArgumentException("agentsPerTick must be > 0");
        }
        this.population = population;
        this.agentsPerTick = agentsPerTick;
        this.interval = intervalFor(population, agentsPerTick);
    }

    /**
     * Computes the population-scaled interval.
     *
     * @param population    total agents ({@code >= 0})
     * @param agentsPerTick maximum agents per tick ({@code > 0})
     * @return interval in ticks ({@code >= 1})
     */
    public static int intervalFor(int population, int agentsPerTick) {
        if (population < 0 || agentsPerTick <= 0) {
            throw new IllegalArgumentException("population must be >= 0 and agentsPerTick > 0");
        }
        long scaled = ((long) population + (long) agentsPerTick - 1L) / agentsPerTick;
        return (int) Math.max(MIN_INTERVAL_TICKS, scaled);
    }

    /**
     * Returns whether an agent should run its scorer this tick.
     *
     * @param gameTime  current game tick ({@code >= 0})
     * @param agentIndex stable agent index ({@code >= 0})
     * @return {@code true} when this agent's slot is due
     */
    public boolean shouldTick(long gameTime, int agentIndex) {
        if (gameTime < 0) {
            throw new IllegalArgumentException("gameTime must be >= 0");
        }
        if (agentIndex < 0) {
            throw new IllegalArgumentException("agentIndex must be >= 0");
        }
        long tickMod = gameTime % this.interval;
        long idxMod = agentIndex % this.interval;
        return (tickMod + idxMod) % this.interval == 0L;
    }

    /** @return configured population */
    public int population() {
        return this.population;
    }

    /** @return configured maximum agents per tick */
    public int agentsPerTick() {
        return this.agentsPerTick;
    }

    /** @return effective throttling interval in ticks */
    public int interval() {
        return this.interval;
    }

    /** @return example interval for a population at the default 10-agent budget */
    public static int defaultInterval(int population) {
        return intervalFor(population, 10);
    }

    /** @return shift length in ticks used by the simulation */
    public static int ticksPerShift() {
        return SimulationConstants.TICKS_PER_SHIFT;
    }
}
