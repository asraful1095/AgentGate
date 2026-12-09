#!/usr/bin/env python3
"""QA2 cross-check from inside the JVM: estimates p50/p95/p99 of the
agentgate_gateway_overhead histogram (gateway time without the tool)."""
import re
import sys

import aglib

NAME = "agentgate_gateway_overhead_seconds"


def quantile(buckets, total, q):
    for upper, count in buckets:
        if count >= q * total:
            return upper
    return float("inf")


def main():
    status, text, _ = aglib.request("GET", aglib.GATEWAY + "/actuator/prometheus", "agentgate-admin")
    if status != 200 or not isinstance(text, str):
        sys.exit(f"metrics endpoint returned {status}")
    buckets = sorted((float("inf") if le == "+Inf" else float(le), float(c)) for le, c in
                     re.findall(NAME + r'_bucket\{[^}]*le="([^"]+)"[^}]*\}\s+([0-9.eE+-]+)', text))
    total = re.search(NAME + r'_count(?:\{[^}]*\})?\s+([0-9.eE+-]+)', text)
    total_sum = re.search(NAME + r'_sum(?:\{[^}]*\})?\s+([0-9.eE+-]+)', text)
    worst = re.search(NAME + r'_max(?:\{[^}]*\})?\s+([0-9.eE+-]+)', text)
    if not buckets or not total:
        sys.exit("overhead histogram not found")
    n = float(total.group(1))
    result = {
        "samples": int(n),
        "meanMs": round(float(total_sum.group(1)) / n * 1000, 3),
        "p50MsUpTo": round(quantile(buckets, n, 0.50) * 1000, 3),
        "p95MsUpTo": round(quantile(buckets, n, 0.95) * 1000, 3),
        "p99MsUpTo": round(quantile(buckets, n, 0.99) * 1000, 3),
        "maxMsRecent": round(float(worst.group(1)) * 1000, 3) if worst else None,
    }
    result["pass"] = result["p95MsUpTo"] <= 30
    print(result)
    print("(pNN values are bucket upper bounds: the true value is at or below them)")
    print("Raw results:", aglib.save("qa2-metric", result))


if __name__ == "__main__":
    main()
