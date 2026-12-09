package com.agentgate.agentgate.limits;

import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SlidingWindowCounterTest {

    @Test
    void limitsWithinWindowAndRecoversAfterIt() {
        AtomicLong now = new AtomicLong(0);
        SlidingWindowCounter counter = new SlidingWindowCounter(Duration.ofHours(1), now::get);
        for (int i = 0; i < 20; i++) {
            assertTrue(counter.tryAcquire("writes:bot", 20));
            now.addAndGet(Duration.ofSeconds(10).toNanos());
        }
        assertFalse(counter.tryAcquire("writes:bot", 20));
        assertEquals(20, counter.count("writes:bot"));
        assertTrue(counter.tryAcquire("writes:other", 20));

        now.addAndGet(Duration.ofMinutes(57).toNanos());
        assertTrue(counter.tryAcquire("writes:bot", 20));
    }
}
