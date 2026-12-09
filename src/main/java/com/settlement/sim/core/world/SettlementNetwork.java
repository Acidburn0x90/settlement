package com.settlement.sim.core.world;

import com.settlement.sim.core.town.SettlementStage;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.PriorityQueue;
import java.util.Set;
import java.util.UUID;

/**
 * Regional settlement trade graph combining a Gravity model, XTENT distance attenuation,
 * merchant routing, and scarcity-driven trade offers.
 * <p>
 * Gravity flow scales with origin and destination population and falls with distance; XTENT
 * adds exponential attenuation so remote towns trade only a trickle.
 * <p>
 * Pure-Java domain model with zero Minecraft dependencies.
 */
public final class SettlementNetwork {

    /** Population exponent for the origin settlement. */
    public static final double GRAVITY_ORIGIN_EXPONENT = 0.8;

    /** Population exponent for the destination settlement. */
    public static final double GRAVITY_DESTINATION_EXPONENT = 0.8;

    /** Distance decay exponent. */
    public static final double GRAVITY_DISTANCE_EXPONENT = 1.5;

    /** Minimum distance used to avoid division by zero for co-located towns. */
    public static final double MIN_DISTANCE = 1.0;

    /** XTENT attenuation scale in blocks. */
    public static final double XTENT_SCALE = 256.0;

    /** Scarcity price multiplier for a town with a surplus. */
    public static final double SURPLUS_PRICE_MULTIPLIER = 0.85;

    /** Maximum scarcity premium multiplier. */
    public static final double MAX_SCARCITY_MULTIPLIER = 2.0;

    /**
     * Candidate edge used while matching surplus to deficit.
     */
    private record Candidate(UUID from, UUID to, double strength) {
    }

    private static final Comparator<Candidate> STRONGEST_FIRST = Comparator
            .comparingDouble(Candidate::strength).reversed()
            .thenComparing(Candidate::from, SettlementNetwork::compareUuidsUnsigned)
            .thenComparing(Candidate::to, SettlementNetwork::compareUuidsUnsigned);

    private static int compareUuidsUnsigned(UUID a, UUID b) {
        int msb = Long.compareUnsigned(a.getMostSignificantBits(), b.getMostSignificantBits());
        return msb != 0 ? msb : Long.compareUnsigned(a.getLeastSignificantBits(), b.getLeastSignificantBits());
    }

    private final Map<UUID, SettlementNode> nodes = new LinkedHashMap<>();
    private final Map<UUID, Set<UUID>> links = new HashMap<>();

    /**
     * Adds or replaces a settlement node.
     *
     * @param node node to add
     * @return this network for chaining
     * @throws IllegalArgumentException if {@code node} is {@code null}
     */
    public SettlementNetwork addNode(SettlementNode node) {
        if (node == null) {
            throw new IllegalArgumentException("node must not be null");
        }
        this.nodes.put(node.id(), node);
        return this;
    }

    /**
     * Adds an undirected road link between two known settlements.
     *
     * @param a first settlement
     * @param b second settlement
     * @throws IllegalArgumentException if either endpoint is unknown or identical
     */
    public void link(UUID a, UUID b) {
        if (a == null || b == null) {
            throw new IllegalArgumentException("endpoints must not be null");
        }
        if (a.equals(b)) {
            throw new IllegalArgumentException("cannot link a settlement to itself");
        }
        if (!this.nodes.containsKey(a) || !this.nodes.containsKey(b)) {
            throw new IllegalArgumentException("both endpoints must be registered nodes");
        }
        this.links.computeIfAbsent(a, key -> new LinkedHashSet<>()).add(b);
        this.links.computeIfAbsent(b, key -> new LinkedHashSet<>()).add(a);
    }

    /**
     * Returns a settlement node.
     *
     * @param id settlement identifier
     * @return node, or empty when unknown
     */
    public Optional<SettlementNode> node(UUID id) {
        return Optional.ofNullable(this.nodes.get(id));
    }

    /** @return immutable view of all nodes in insertion order */
    public List<SettlementNode> nodes() {
        return List.copyOf(this.nodes.values());
    }

    /** @return number of nodes */
    public int size() {
        return this.nodes.size();
    }

    /**
     * Computes raw gravity flow from {@code from} to {@code to}.
     *
     * @param from origin settlement
     * @param to   destination settlement
     * @return gravity strength ({@code >= 0.0})
     */
    public double gravityFlow(UUID from, UUID to) {
        SettlementNode origin = this.requireNode(from);
        SettlementNode destination = this.requireNode(to);
        if (origin.id().equals(destination.id())) {
            return 0.0;
        }
        double distance = Math.max(MIN_DISTANCE, origin.distanceTo(destination));
        return Math.pow(origin.population(), GRAVITY_ORIGIN_EXPONENT)
                * Math.pow(destination.population(), GRAVITY_DESTINATION_EXPONENT)
                / Math.pow(distance, GRAVITY_DISTANCE_EXPONENT);
    }

    /**
     * Computes XTENT-attenuated flow (gravity multiplied by exponential distance decay).
     *
     * @param from origin settlement
     * @param to   destination settlement
     * @return attenuated flow strength
     */
    public double xtentFlow(UUID from, UUID to) {
        SettlementNode origin = this.requireNode(from);
        SettlementNode destination = this.requireNode(to);
        if (origin.id().equals(destination.id())) {
            return 0.0;
        }
        double rawDistance = origin.distanceTo(destination);
        double clampedDistance = Math.max(MIN_DISTANCE, rawDistance);
        double gravity = Math.pow(origin.population(), GRAVITY_ORIGIN_EXPONENT)
                * Math.pow(destination.population(), GRAVITY_DESTINATION_EXPONENT)
                / Math.pow(clampedDistance, GRAVITY_DISTANCE_EXPONENT);
        return gravity * Math.exp(-rawDistance / XTENT_SCALE);
    }

    /**
     * Matches resource surpluses to deficits across the network, strongest gravity pairs first.
     *
     * @return immutable list of trades
     */
    public List<TradeFlow> planFlows() {
        List<TradeFlow> flows = new ArrayList<>();
        for (TradeResource resource : TradeResource.values()) {
            Map<UUID, Long> remaining = new HashMap<>();
            for (SettlementNode node : this.nodes.values()) {
                remaining.put(node.id(), node.surplusOf(resource));
            }

            List<Candidate> candidates = new ArrayList<>();
            for (SettlementNode seller : this.nodes.values()) {
                if (remaining.get(seller.id()) <= 0) {
                    continue;
                }
                for (SettlementNode buyer : this.nodes.values()) {
                    if (remaining.get(buyer.id()) >= 0) {
                        continue;
                    }
                    double strength = this.xtentFlow(seller.id(), buyer.id());
                    if (strength > 0.0) {
                        candidates.add(new Candidate(seller.id(), buyer.id(), strength));
                    }
                }
            }
            candidates.sort(STRONGEST_FIRST);

            for (Candidate candidate : candidates) {
                long available = remaining.get(candidate.from());
                long rawBalance = remaining.get(candidate.to());
                long deficit = rawBalance == Long.MIN_VALUE ? Long.MAX_VALUE : -rawBalance;
                long amount = Math.min(available, deficit);
                if (amount <= 0) {
                    continue;
                }
                remaining.put(candidate.from(), available - amount);
                remaining.put(candidate.to(), rawBalance + amount);
                flows.add(new TradeFlow(candidate.from(), candidate.to(), resource, amount, candidate.strength()));
            }
        }
        return List.copyOf(flows);
    }

    /**
     * Finds the shortest road route between two settlements.
     * <p>
     * When no explicit links exist the graph is treated as fully connected using direct distances,
     * so by the triangle inequality the direct edge is always optimal.
     *
     * @param from origin settlement
     * @param to   destination settlement
     * @return settlement IDs from origin to destination, or empty when unreachable
     */
    public List<UUID> route(UUID from, UUID to) {
        this.requireNode(from);
        this.requireNode(to);
        if (from.equals(to)) {
            return List.of(from);
        }
        if (this.links.isEmpty()) {
            return List.of(from, to);
        }

        Map<UUID, Double> distances = new HashMap<>();
        Map<UUID, UUID> previous = new HashMap<>();
        PriorityQueue<Map.Entry<UUID, Double>> queue = new PriorityQueue<>(
                Comparator.<Map.Entry<UUID, Double>>comparingDouble(Map.Entry::getValue)
                        .thenComparing(Map.Entry::getKey, SettlementNetwork::compareUuidsUnsigned));
        for (UUID id : this.nodes.keySet()) {
            distances.put(id, Double.POSITIVE_INFINITY);
        }
        distances.put(from, 0.0);
        queue.add(Map.entry(from, 0.0));

        while (!queue.isEmpty()) {
            Map.Entry<UUID, Double> current = queue.poll();
            if (current.getValue() > distances.get(current.getKey())) {
                continue;
            }
            if (current.getKey().equals(to)) {
                break;
            }
            SettlementNode currentNode = this.requireNode(current.getKey());
            for (UUID neighbor : this.links.getOrDefault(current.getKey(), Set.of())) {
                double weight = currentNode.distanceTo(this.requireNode(neighbor));
                double candidate = current.getValue() + weight;
                if (candidate < distances.get(neighbor)) {
                    distances.put(neighbor, candidate);
                    previous.put(neighbor, current.getKey());
                    queue.add(Map.entry(neighbor, candidate));
                }
            }
        }

        if (!Double.isFinite(distances.get(to))) {
            return List.of();
        }

        List<UUID> path = new ArrayList<>();
        UUID cursor = to;
        while (cursor != null) {
            path.add(cursor);
            cursor = previous.get(cursor);
        }
        Collections.reverse(path);
        return List.copyOf(path);
    }

    /**
     * Builds a scarcity-priced trade offer for one settlement.
     *
     * @param settlement settlement making the offer
     * @param resource   resource offered
     * @param amount     units offered ({@code > 0})
     * @return immutable {@link ScarcityTradeOffer}
     * @throws IllegalArgumentException if the settlement is unknown or {@code amount <= 0}
     */
    public ScarcityTradeOffer offer(UUID settlement, TradeResource resource, long amount) {
        SettlementNode node = this.requireNode(settlement);
        if (resource == null) {
            throw new IllegalArgumentException("resource must not be null");
        }
        if (amount <= 0) {
            throw new IllegalArgumentException("amount must be > 0");
        }

        long balance = node.surplusOf(resource);
        double scarcity;
        if (balance >= 0) {
            scarcity = SURPLUS_PRICE_MULTIPLIER;
        } else {
            scarcity = Math.min(MAX_SCARCITY_MULTIPLIER, 1.0 - (double) balance / amount);
        }
        SettlementStage stage = SettlementStage.forPopulation(node.population());
        double emeralds = resource.basePrice() * scarcity * stage.getTradeDiscountMultiplier() * amount;
        return new ScarcityTradeOffer(node.id(), resource, amount, emeralds, scarcity);
    }

    private SettlementNode requireNode(UUID id) {
        SettlementNode node = id == null ? null : this.nodes.get(id);
        if (node == null) {
            throw new IllegalArgumentException("unknown settlement: " + id);
        }
        return node;
    }
}
