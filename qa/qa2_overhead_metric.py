#!/usr/bin/env python3
"""QA2 cross-check from inside the JVM: reads the agentgate_gateway_overhead
histogram (time spent in AgentGate excluding the downstream tool) from
/actuator/prometheus and prints its p95. Run right after the k6 test."""
import re
import sys

import aglib


def main():
    status, text, _ = aglib.request("GET", aglib.GATEWAY + "/actuator/prometheus", "agentgate-admin")
    if status != 200:
        sys.exit(f"metrics endpoint returned {status}")
    quantiles = dict(re.findall(
        r'agentgate_gateway_overhead_seconds\{[^}]*quantile="([0-9.]+)"[^}]*\}\s+([0-9.eE+-]+)', text))
    count = re.search(r'agentgate_gateway_overhead_seconds_count\{[^}]*\}\s+([0-9.eE+-]+)', text)
    result = {q: round(float(v) * 1000, 3) for q, v in quantiles.items()}
    payload = {"overheadMsByQuantile": result,
               "samples": float(count.group(1)) if count else None,
               "pass": result.get("0.95", 1e9) <= 30}
    print(payload)
    aglib.save("qa2-metric", payload)


if __name__ == "__main__":
    main()
