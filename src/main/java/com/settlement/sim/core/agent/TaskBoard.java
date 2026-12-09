package com.settlement.sim.core.agent;

import com.settlement.sim.core.IntPos;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Thread-safe atomic target reservation board shared by all villager agents in a settlement.
 * <p>
 * Exactly one claimant can own a target position at a time; the reservation is acquired with
 * {@link ConcurrentHashMap#putIfAbsent} so concurrent agents cannot double-book the same tree,
 * crop, or construction site.
 * <p>
 * Pure-Java domain model with zero Minecraft dependencies.
 */
public final class TaskBoard {

    /** Target position to owning agent. */
    private final ConcurrentHashMap<IntPos, UUID> reservations = new ConcurrentHashMap<>();

    /**
     * Atomically reserves {@code target} for {@code claimant}.
     *
     * @param target   target position
     * @param claimant owning agent
     * @return {@code true} if the reservation was acquired; {@code false} if already owned
     * @throws NullPointerException if either argument is {@code null}
     */
    public boolean tryReserve(IntPos target, UUID claimant) {
        Objects.requireNonNull(target, "target");
        Objects.requireNonNull(claimant, "claimant");
        return this.reservations.putIfAbsent(target, claimant) == null;
    }

    /**
     * Releases a reservation only when {@code claimant} is the current owner.
     *
     * @param target   target position
     * @param claimant requesting agent
     * @return {@code true} if the reservation was removed
     * @throws NullPointerException if either argument is {@code null}
     */
    public boolean release(IntPos target, UUID claimant) {
        Objects.requireNonNull(target, "target");
        Objects.requireNonNull(claimant, "claimant");
        return this.reservations.remove(target, claimant);
    }

    /**
     * Releases every reservation owned by {@code claimant}.
     *
     * @param claimant agent whose reservations are released
     * @return number of reservations removed
     * @throws NullPointerException if {@code claimant} is {@code null}
     */
    public int releaseAll(UUID claimant) {
        Objects.requireNonNull(claimant, "claimant");
        int removed = 0;
        for (Map.Entry<IntPos, UUID> entry : this.reservations.entrySet()) {
            if (entry.getValue().equals(claimant) && this.reservations.remove(entry.getKey(), claimant)) {
                removed++;
            }
        }
        return removed;
    }

    /**
     * Returns the current owner of a target.
     *
     * @param target target position
     * @return owning agent, or empty when unreserved
     * @throws NullPointerException if {@code target} is {@code null}
     */
    public Optional<UUID> owner(IntPos target) {
        Objects.requireNonNull(target, "target");
        return Optional.ofNullable(this.reservations.get(target));
    }

    /** @return {@code true} while any agent owns {@code target} */
    public boolean isReserved(IntPos target) {
        return this.owner(target).isPresent();
    }

    /** @return number of active reservations */
    public int reservedCount() {
        return this.reservations.size();
    }

    /** @return immutable snapshot of the current reservation table */
    public Map<IntPos, UUID> snapshot() {
        return Map.copyOf(this.reservations);
    }

    /**
     * Reserves the nearest still-unclaimed candidate within {@code maxDistance}.
     * <p>
     * Candidates are ordered by distance, then coordinate, so ties are deterministic.
     * Uses a single-pass zero-allocation fast path when uncontended and falls back to full sorting
     * only if a concurrent claimant wins the race.
     *
     * @param origin      agent position used for distance ranking
     * @param candidates  candidate targets
     * @param claimant    owning agent
     * @param maxDistance inclusive maximum Euclidean distance
     * @return the reserved position, or empty when nothing claimable is in range
     * @throws NullPointerException     if {@code origin}, {@code candidates}, or {@code claimant} is {@code null}
     * @throws IllegalArgumentException if {@code maxDistance} is negative or non-finite
     */
    public Optional<IntPos> reserveNearest(IntPos origin, Collection<IntPos> candidates, UUID claimant, double maxDistance) {
        Objects.requireNonNull(origin, "origin");
        Objects.requireNonNull(candidates, "candidates");
        Objects.requireNonNull(claimant, "claimant");
        if (!Double.isFinite(maxDistance) || maxDistance < 0.0) {
            throw new IllegalArgumentException("maxDistance must be finite and >= 0");
        }

        double maxDistSq = maxDistance * maxDistance;
        IntPos best = null;
        long bestDistSq = Long.MAX_VALUE;
        for (IntPos candidate : candidates) {
            if (candidate == null || this.reservations.containsKey(candidate)) {
                continue;
            }
            long distSq = origin.distanceSquared(candidate);
            if ((double) distSq <= maxDistSq
                    && (best == null || distSq < bestDistSq || (distSq == bestDistSq && candidate.compareTo(best) < 0))) {
                best = candidate;
                bestDistSq = distSq;
            }
        }
        if (best == null) {
            return Optional.empty();
        }
        if (this.tryReserve(best, claimant)) {
            return Optional.of(best);
        }

        List<IntPos> ordered = new ArrayList<>(candidates.size());
        for (IntPos candidate : candidates) {
            if (candidate != null
                    && !this.reservations.containsKey(candidate)
                    && (double) origin.distanceSquared(candidate) <= maxDistSq) {
                ordered.add(candidate);
            }
        }
        ordered.sort(Comparator.comparingLong((IntPos pos) -> origin.distanceSquared(pos))
                .thenComparing(Comparator.naturalOrder()));

        for (IntPos candidate : ordered) {
            if (this.tryReserve(candidate, claimant)) {
                return Optional.of(candidate);
            }
        }
        return Optional.empty();
    }
}
