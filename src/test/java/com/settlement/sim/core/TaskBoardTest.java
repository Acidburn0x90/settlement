package com.settlement.sim.core;

import com.settlement.sim.core.agent.TaskBoard;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TaskBoardTest {

    @Test
    @DisplayName("only one claimant can reserve a target")
    void reservationIsExclusive() {
        TaskBoard board = new TaskBoard();
        IntPos target = new IntPos(10, 64, 10);
        UUID alice = UUID.randomUUID();
        UUID bob = UUID.randomUUID();

        assertTrue(board.tryReserve(target, alice));
        assertFalse(board.tryReserve(target, bob));
        assertEquals(alice, board.owner(target).orElseThrow());
        assertEquals(1, board.reservedCount());
    }

    @Test
    @DisplayName("release requires the owning claimant")
    void releaseRequiresOwner() {
        TaskBoard board = new TaskBoard();
        IntPos target = new IntPos(1, 2, 3);
        UUID owner = UUID.randomUUID();
        UUID stranger = UUID.randomUUID();
        board.tryReserve(target, owner);

        assertFalse(board.release(target, stranger));
        assertTrue(board.isReserved(target));
        assertTrue(board.release(target, owner));
        assertFalse(board.isReserved(target));
    }

    @Test
    @DisplayName("releaseAll removes only the caller's reservations")
    void releaseAllIsScoped() {
        TaskBoard board = new TaskBoard();
        UUID alice = UUID.randomUUID();
        UUID bob = UUID.randomUUID();
        board.tryReserve(new IntPos(0, 0, 0), alice);
        board.tryReserve(new IntPos(1, 0, 0), alice);
        board.tryReserve(new IntPos(2, 0, 0), bob);

        assertEquals(2, board.releaseAll(alice));
        assertEquals(1, board.reservedCount());
        assertTrue(board.isReserved(new IntPos(2, 0, 0)));
    }

    @Test
    @DisplayName("reserveNearest picks the closest unclaimed target deterministically")
    void reserveNearest() {
        TaskBoard board = new TaskBoard();
        UUID agent = UUID.randomUUID();
        IntPos origin = new IntPos(0, 0, 0);
        List<IntPos> candidates = List.of(
                new IntPos(10, 0, 0),
                new IntPos(2, 0, 0),
                new IntPos(5, 0, 0)
        );

        assertEquals(new IntPos(2, 0, 0), board.reserveNearest(origin, candidates, agent, 20.0).orElseThrow());
        assertEquals(new IntPos(5, 0, 0), board.reserveNearest(origin, candidates, agent, 20.0).orElseThrow());
        assertEquals(new IntPos(10, 0, 0), board.reserveNearest(origin, candidates, agent, 20.0).orElseThrow());
        assertTrue(board.reserveNearest(origin, candidates, agent, 20.0).isEmpty());
    }

    @Test
    @DisplayName("reserveNearest honours the maximum distance")
    void reserveNearestRange() {
        TaskBoard board = new TaskBoard();
        UUID agent = UUID.randomUUID();
        assertTrue(board.reserveNearest(
                new IntPos(0, 0, 0), List.of(new IntPos(4, 0, 0)), agent, 3.0).isEmpty());
        assertEquals(new IntPos(4, 0, 0), board.reserveNearest(
                new IntPos(0, 0, 0), List.of(new IntPos(4, 0, 0)), agent, 4.0).orElseThrow());
    }

    @Test
    @DisplayName("concurrent claims never double-book a target")
    void concurrentClaimsAreAtomic() throws InterruptedException {
        TaskBoard board = new TaskBoard();
        IntPos target = new IntPos(7, 70, 7);
        int workers = 32;
        ExecutorService pool = Executors.newFixedThreadPool(workers);
        CountDownLatch start = new CountDownLatch(1);
        AtomicInteger victories = new AtomicInteger();
        for (int i = 0; i < workers; i++) {
            pool.submit(() -> {
                try {
                    start.await();
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    return;
                }
                if (board.tryReserve(target, UUID.randomUUID())) {
                    victories.incrementAndGet();
                }
            });
        }
        start.countDown();
        pool.shutdown();
        assertTrue(pool.awaitTermination(10, TimeUnit.SECONDS));
        assertEquals(1, victories.get());
        assertEquals(1, board.reservedCount());
    }

    @Test
    @DisplayName("null arguments are rejected")
    void nullValidation() {
        TaskBoard board = new TaskBoard();
        assertThrows(NullPointerException.class, () -> board.tryReserve(null, UUID.randomUUID()));
        assertThrows(NullPointerException.class, () -> board.tryReserve(new IntPos(0, 0, 0), null));
        assertThrows(NullPointerException.class, () -> board.owner(null));
        assertThrows(NullPointerException.class, () -> board.releaseAll(null));
        assertThrows(IllegalArgumentException.class, () -> board.reserveNearest(
                new IntPos(0, 0, 0), List.of(), UUID.randomUUID(), -1.0));
    }
}
