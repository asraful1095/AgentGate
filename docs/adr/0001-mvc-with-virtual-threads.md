# ADR-0001: Spring MVC on virtual threads instead of WebFlux

## Context
AgentGate sits on the request path of every tool call (QA2: at most 30 ms added at p95 at
100 calls/s). Each call does blocking work: JDBC (quota upsert), HTTP to the downstream tool,
and Spring Security. The MCP Streamable HTTP transport allows plain JSON responses, so the
gateway does not need server-sent event streams.

## Options
1. **Spring WebFlux** (reactive): high concurrency with few threads, but JDBC, JPA and
   Resilience4j's blocking API would need `R2DBC` or `boundedElastic` offloading, and every
   guard would become a `Mono` - harder to read, debug and defend.
2. **Spring MVC on platform threads**: simple, but slow downstream tools could exhaust the
   Tomcat pool (200 threads) and stall unrelated agents.
3. **Spring MVC on virtual threads** (`spring.threads.virtual.enabled=true`): blocking code
   style, one cheap virtual thread per request, so a slow tool only parks its own thread.

## Decision
Option 3. The whole pipeline is ordinary imperative code; trace context, `SecurityContext`
and transactions stay thread-bound and work unchanged.

## Consequences
- + Guards, invokers and tests are straightforward; no reactive operators.
- + Slow or hanging tools do not starve the server (each waits on its own virtual thread,
  bounded by the per-tool read timeout).
- − `synchronized` blocks pin carrier threads on Java 21; hot paths use
  `ConcurrentHashMap` and short critical sections (`SlidingWindowCounter`).
- − The JDBC pool (20 connections) is now the real concurrency limit; it is sized for 100 calls/s.

## Evidence
- QA2 k6 run at 100 calls/s (2026-12-09, one laptop): p95 direct 1.40 ms, through gateway 28.50 ms,
  overhead 27.10 ms, within the 30 ms limit (`qa/results/qa2-result.json`).
- In-JVM overhead histogram: mean 0.14 ms, p95 <= 1.0 ms over 6,460 calls
  (`qa/results/qa2-metric-20261209-215251.json`). Blocking JDBC and HTTP on virtual threads
  added no measurable queueing at this load.
