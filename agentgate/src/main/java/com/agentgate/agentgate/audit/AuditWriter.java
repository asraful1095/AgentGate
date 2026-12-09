package com.agentgate.agentgate.audit;

import com.agentgate.agentgate.common.AgentGateProperties;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.SmartLifecycle;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Single-writer audit appender. One thread drains a queue and appends
 * batches, so the hash chain is extended strictly in order without
 * row-lock contention on the request path (QA2). If the database is down,
 * the batch is retried until it succeeds, so audit records survive a
 * policy-store outage (QA4). Trade-off (ADR-0004): records still in memory
 * are lost if the JVM crashes.
 */
@Component
public class AuditWriter implements SmartLifecycle {

    private static final Logger log = LoggerFactory.getLogger(AuditWriter.class);
    private static final int BATCH = 200;

    private final AuditRepository repository;
    private final boolean async;
    private final LinkedBlockingQueue<AuditEvent> queue = new LinkedBlockingQueue<>(100_000);
    private final AtomicInteger inFlight = new AtomicInteger();
    private volatile boolean running;
    private Thread worker;

    public AuditWriter(AuditRepository repository, AgentGateProperties properties, MeterRegistry meters) {
        this.repository = repository;
        this.async = properties.audit().async();
        Gauge.builder("agentgate.audit.queue.size", queue, LinkedBlockingQueue::size)
                .description("Audit events waiting to be written")
                .register(meters);
    }

    public void submit(AuditEvent event) {
        if (!async || !running) {
            repository.append(List.of(event));
            return;
        }
        if (!queue.offer(event)) {
            log.warn("Audit queue full; writing on the caller thread");
            repository.append(List.of(event));
        }
    }

    /** Blocks until every queued event is stored or the timeout passes. */
    public boolean flush(Duration timeout) {
        long deadline = System.nanoTime() + timeout.toNanos();
        while (System.nanoTime() < deadline) {
            if (queue.isEmpty() && inFlight.get() == 0) {
                return true;
            }
            try {
                Thread.sleep(10);
            } catch (InterruptedException exception) {
                Thread.currentThread().interrupt();
                return false;
            }
        }
        return queue.isEmpty() && inFlight.get() == 0;
    }

    private void loop() {
        List<AuditEvent> batch = new ArrayList<>(BATCH);
        while (running || !queue.isEmpty() || !batch.isEmpty()) {
            try {
                if (batch.isEmpty()) {
                    AuditEvent first = queue.poll(200, TimeUnit.MILLISECONDS);
                    if (first == null) {
                        continue;
                    }
                    inFlight.incrementAndGet();
                    batch.add(first);
                    inFlight.addAndGet(queue.drainTo(batch, BATCH - 1));
                }
                repository.append(batch);
                inFlight.addAndGet(-batch.size());
                batch.clear();
            } catch (InterruptedException exception) {
                Thread.currentThread().interrupt();
                return;
            } catch (RuntimeException exception) {
                log.error("Audit append failed ({} events held, will retry): {}",
                        batch.size(), exception.getMessage());
                if (!running) {
                    return;
                }
                sleepQuietly();
            }
        }
    }

    private static void sleepQuietly() {
        try {
            Thread.sleep(1000);
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
        }
    }

    @Override
    public void start() {
        running = true;
        worker = Thread.ofPlatform().name("agentgate-audit-writer").daemon(true).start(this::loop);
    }

    @Override
    public void stop() {
        running = false;
        if (worker != null) {
            try {
                worker.join(5000);
            } catch (InterruptedException exception) {
                Thread.currentThread().interrupt();
            }
        }
    }

    @Override
    public boolean isRunning() {
        return running;
    }
}
