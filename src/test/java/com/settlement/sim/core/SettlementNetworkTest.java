package com.settlement.sim.core;

import com.settlement.sim.core.world.ScarcityTradeOffer;
import com.settlement.sim.core.world.SettlementNetwork;
import com.settlement.sim.core.world.SettlementNode;
import com.settlement.sim.core.world.TradeFlow;
import com.settlement.sim.core.world.TradeResource;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SettlementNetworkTest {

    private static SettlementNode node(UUID id, double x, double z, int population, long grain) {
        return new SettlementNode(id, x, z, population, Map.of(TradeResource.GRAIN, grain));
    }

    @Test
    @DisplayName("gravity and XTENT flows decay with distance")
    void gravityDecaysWithDistance() {
        SettlementNetwork network = new SettlementNetwork();
        UUID a = UUID.randomUUID();
        UUID b = UUID.randomUUID();
        UUID c = UUID.randomUUID();
        network.addNode(node(a, 0, 0, 50, 0))
                .addNode(node(b, 100, 0, 50, 0))
                .addNode(node(c, 1_000, 0, 50, 0));

        assertTrue(network.gravityFlow(a, b) > network.gravityFlow(a, c));
        assertTrue(network.xtentFlow(a, b) > network.xtentFlow(a, c));
        assertEquals(0.0, network.gravityFlow(a, a), 1e-9);
    }

    @Test
    @DisplayName("surplus flows to the deficit until satisfied")
    void surplusMeetsDeficit() {
        SettlementNetwork network = new SettlementNetwork();
        UUID seller = UUID.randomUUID();
        UUID buyer = UUID.randomUUID();
        network.addNode(node(seller, 0, 0, 40, 100))
                .addNode(node(buyer, 50, 0, 40, -60));

        List<TradeFlow> flows = network.planFlows();
        assertEquals(1, flows.size());
        TradeFlow flow = flows.get(0);
        assertEquals(seller, flow.from());
        assertEquals(buyer, flow.to());
        assertEquals(TradeResource.GRAIN, flow.resource());
        assertEquals(60, flow.amount());
        assertTrue(flow.flowStrength() > 0.0);
    }

    @Test
    @DisplayName("merchant routing prefers the shorter linked road")
    void merchantRouting() {
        SettlementNetwork network = new SettlementNetwork();
        UUID a = UUID.randomUUID();
        UUID b = UUID.randomUUID();
        UUID c = UUID.randomUUID();
        UUID d = UUID.randomUUID();
        network.addNode(node(a, 0, 0, 20, 0))
                .addNode(node(b, 10, 0, 20, 0))
                .addNode(node(c, 11, 0, 20, 0))
                .addNode(node(d, 100, 0, 20, 0));
        network.link(a, b);
        network.link(b, c);
        network.link(a, d);
        network.link(d, c);

        assertEquals(List.of(a, b, c), network.route(a, c));
        assertEquals(List.of(a), network.route(a, a));
    }

    @Test
    @DisplayName("scarcity raises prices and higher stages discount them")
    void scarcityPricing() {
        SettlementNetwork network = new SettlementNetwork();
        UUID surplusHamlet = UUID.randomUUID();
        UUID deficitHamlet = UUID.randomUUID();
        UUID surplusTown = UUID.randomUUID();
        network.addNode(node(surplusHamlet, 0, 0, 10, 100))
                .addNode(node(deficitHamlet, 50, 0, 10, -60))
                .addNode(node(surplusTown, 100, 0, 40, 100));

        ScarcityTradeOffer cheap = network.offer(surplusHamlet, TradeResource.GRAIN, 10);
        ScarcityTradeOffer dear = network.offer(deficitHamlet, TradeResource.GRAIN, 10);
        ScarcityTradeOffer town = network.offer(surplusTown, TradeResource.GRAIN, 10);

        assertTrue(dear.emeralds() > cheap.emeralds());
        assertTrue(town.emeralds() < cheap.emeralds());
        assertEquals(SettlementNetwork.SURPLUS_PRICE_MULTIPLIER, cheap.scarcity(), 1e-9);
        assertEquals(2.0, dear.scarcity(), 1e-9);
    }

    @Test
    @DisplayName("Long.MIN_VALUE deficits avoid negation overflow and unlinked routes take the direct path")
    void extremeDeficitAndDirectRoute() {
        SettlementNetwork network = new SettlementNetwork();
        UUID seller = UUID.randomUUID();
        UUID buyer = UUID.randomUUID();
        network.addNode(node(seller, 0, 0, 40, 500))
                .addNode(node(buyer, 100, 0, 40, Long.MIN_VALUE));

        ScarcityTradeOffer dear = network.offer(buyer, TradeResource.GRAIN, 10);
        assertEquals(SettlementNetwork.MAX_SCARCITY_MULTIPLIER, dear.scarcity(), 1e-9);

        List<TradeFlow> flows = network.planFlows();
        assertEquals(1, flows.size());
        assertEquals(500L, flows.get(0).amount());

        assertEquals(List.of(seller, buyer), network.route(seller, buyer));
    }

    @Test
    @DisplayName("unknown endpoints and invalid node data are rejected")
    void validation() {
        SettlementNetwork network = new SettlementNetwork();
        UUID known = UUID.randomUUID();
        network.addNode(node(known, 0, 0, 10, 0));
        UUID unknown = UUID.randomUUID();

        assertThrows(IllegalArgumentException.class, () -> network.gravityFlow(known, unknown));
        assertThrows(IllegalArgumentException.class, () -> network.route(known, unknown));
        assertThrows(IllegalArgumentException.class, () -> network.link(known, unknown));
        assertThrows(IllegalArgumentException.class, () -> network.offer(unknown, TradeResource.GRAIN, 1));
        assertThrows(IllegalArgumentException.class, () -> network.offer(known, TradeResource.GRAIN, 0));
        assertThrows(IllegalArgumentException.class, () -> node(known, 0, 0, -1, 0));
        assertThrows(IllegalArgumentException.class, () -> new SettlementNode(known, 0, 0, 1, null));
        assertThrows(IllegalArgumentException.class, () -> new SettlementNode(null, 0, 0, 1, Map.of()));
    }
}
