package com.settlement.sim.core;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class IntPosTest {

    @Test
    @DisplayName("offset adds deltas and rejects integer overflow")
    void offsetAndOverflow() {
        assertEquals(new IntPos(4, 6, 8), new IntPos(1, 2, 3).offset(3, 4, 5));
        assertThrows(ArithmeticException.class, () -> new IntPos(Integer.MAX_VALUE, 0, 0).offset(1, 0, 0));
    }

    @Test
    @DisplayName("distance is Euclidean and overflow-safe")
    void distance() {
        assertEquals(5.0, new IntPos(0, 0, 0).distance(new IntPos(3, 4, 0)), 1e-9);
        assertEquals(25L, new IntPos(0, 0, 0).distanceSquared(new IntPos(3, 4, 0)));
        assertEquals(
                3.0,
                new IntPos(Integer.MAX_VALUE, 0, 0).distance(new IntPos(Integer.MAX_VALUE - 3, 0, 0)),
                1e-9
        );
    }

    @Test
    @DisplayName("natural ordering is bottom-up then west-east then north-south")
    void ordering() {
        assertEquals(-1, new IntPos(0, 1, 0).compareTo(new IntPos(5, 2, 5)));
        assertEquals(-1, new IntPos(1, 0, 0).compareTo(new IntPos(2, 0, 0)));
        assertEquals(-1, new IntPos(0, 0, 1).compareTo(new IntPos(0, 0, 2)));
        assertEquals(0, new IntPos(1, 2, 3).compareTo(new IntPos(1, 2, 3)));
    }
}
