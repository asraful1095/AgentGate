package com.agentgate.agentgate.limits;

import java.time.Duration;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.LongSupplier;

/**
 * Thread-safe sliding-window counter keyed by string. Each key keeps the
 * timestamps of accepted events inside the window. Memory is bounded by
 * the limit per key.
 */
public class SlidingWindowCounter {

    private final long windowNanos;
    private final LongSupplier clock;
    private final ConcurrentHashMap<String, Deque<Long>> windows = new ConcurrentHashMap<>();

    public SlidingWindowCounter(Duration window) {
        this(window, System::nanoTime);
    }

    SlidingWindowCounter(Duration window, LongSupplier clock) {
        this.windowNanos = window.toNanos();
        this.clock = clock;
    }

    /** Records one event if fewer than {@code limit} happened in the window. */
    public boolean tryAcquire(String key, int limit) {
        Deque<Long> events = windows.computeIfAbsent(key, k -> new ArrayDeque<>());
        long now = clock.getAsLong();
        synchronized (events) {
            evict(events, now);
            if (events.size() >= limit) {
                return false;
            }
            events.addLast(now);
            return true;
        }
    }

    /** Checks without recording. */
    public boolean wouldAllow(String key, int limit) {
        Deque<Long> events = windows.get(key);
        if (events == null) {
            return true;
        }
        synchronized (events) {
            evict(events, clock.getAsLong());
            return events.size() < limit;
        }
    }

    public int count(String key) {
        Deque<Long> events = windows.get(key);
        if (events == null) {
            return 0;
        }
        synchronized (events) {
            evict(events, clock.getAsLong());
            return events.size();
        }
    }

    public void reset() {
        windows.clear();
    }

    private void evict(Deque<Long> events, long now) {
        while (!events.isEmpty() && now - events.peekFirst() >= windowNanos) {
            events.removeFirst();
        }
    }
}
