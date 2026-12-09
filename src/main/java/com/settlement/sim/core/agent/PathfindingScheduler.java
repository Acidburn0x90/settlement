package com.settlement.sim.core.agent;

import com.settlement.sim.core.IntPos;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.ArrayDeque;
import java.util.List;
import java.util.Objects;
import java.util.PriorityQueue;
import java.util.UUID;

/**
 * Coarse-to-fine pathfinding scheduler.
 * <p>
 * Every request receives one cheap {@link PathPhase#COARSE} pass first; only after the coarse
 * queue drains do requests receive the expensive {@link PathPhase#FINE} pass. This spreads
 * pathfinding cost across ticks and avoids long server-thread stalls.
 * <p>
 * Pure-Java domain model with zero Minecraft dependencies.
 */
public final class PathfindingScheduler {

    /** Pathfinding refinement phase. */
    public enum PathPhase {
        /** Cheap low-resolution search. */
        COARSE,
        /** Expensive high-resolution refinement. */
        FINE
    }

    /**
     * One pathfinding request.
     *
     * @param agent    requesting agent UUID
     * @param start    start position
     * @param goal     goal position
     * @param priority higher values are scheduled first
     */
    public record PathRequest(UUID agent, IntPos start, IntPos goal, int priority) {
        /** Validates fields. */
        public PathRequest {
            Objects.requireNonNull(agent, "agent");
            Objects.requireNonNull(start, "start");
            Objects.requireNonNull(goal, "goal");
        }
    }

    /**
     * One scheduled work unit.
     *
     * @param request original request
     * @param phase   phase to execute
     */
    public record Scheduled(PathRequest request, PathPhase phase) {
        /** Validates fields. */
        public Scheduled {
            Objects.requireNonNull(request, "request");
            Objects.requireNonNull(phase, "phase");
        }
    }

    private record Entry(long sequence, PathRequest request) {
    }

    private static final Comparator<Entry> PRIORITY_ORDER = Comparator
            .comparingInt((Entry entry) -> entry.request().priority()).reversed()
            .thenComparingLong(Entry::sequence);

    private final int budgetPerTick;
    private final PriorityQueue<Entry> coarse = new PriorityQueue<>(PRIORITY_ORDER);
    private final Deque<PathRequest> fine = new ArrayDeque<>();
    private long sequence;

    /**
     * Creates a scheduler.
     *
     * @param budgetPerTick maximum work units per tick ({@code > 0})
     * @throws IllegalArgumentException if {@code budgetPerTick <= 0}
     */
    public PathfindingScheduler(int budgetPerTick) {
        if (budgetPerTick <= 0) {
            throw new IllegalArgumentException("budgetPerTick must be > 0");
        }
        this.budgetPerTick = budgetPerTick;
    }

    /**
     * Enqueues a request for coarse-then-fine pathfinding.
     *
     * @param request request to enqueue
     * @throws IllegalArgumentException if {@code request} is {@code null}
     */
    public void submit(PathRequest request) {
        if (request == null) {
            throw new IllegalArgumentException("request must not be null");
        }
        this.coarse.add(new Entry(this.sequence++, request));
    }

    /**
     * Returns the work units due this tick.
     *
     * @return ordered coarse or fine work, at most {@code budgetPerTick}
     */
    public List<Scheduled> tick() {
        List<Scheduled> batch = new ArrayList<>(this.budgetPerTick);
        if (!this.coarse.isEmpty()) {
            while (batch.size() < this.budgetPerTick && !this.coarse.isEmpty()) {
                PathRequest request = this.coarse.poll().request();
                this.fine.addLast(request);
                batch.add(new Scheduled(request, PathPhase.COARSE));
            }
            return List.copyOf(batch);
        }
        while (batch.size() < this.budgetPerTick && !this.fine.isEmpty()) {
            batch.add(new Scheduled(this.fine.removeFirst(), PathPhase.FINE));
        }
        return List.copyOf(batch);
    }

    /** @return {@code true} when no work remains */
    public boolean isIdle() {
        return this.coarse.isEmpty() && this.fine.isEmpty();
    }

    /** @return total pending work units (coarse plus fine) */
    public int pending() {
        return this.coarse.size() + this.fine.size();
    }

    /** @return configured work budget per tick */
    public int budgetPerTick() {
        return this.budgetPerTick;
    }
}
