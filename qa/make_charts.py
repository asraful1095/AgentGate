#!/usr/bin/env python3
"""Draws the evidence charts (C9) as SVG files in docs/charts/ (standard library only).
Numbers come from the raw result files named in each chart's source line.
Usage: python3 qa/make_charts.py"""
import pathlib

OUT = pathlib.Path(__file__).resolve().parent.parent / "docs" / "charts"
INK, QUIET, GRID = "#1f2328", "#59636e", "#d1d9e0"
BLUE, ORANGE, GREEN, GREY, RED = "#2f6fdd", "#e0823d", "#2da44e", "#9aa4ae", "#cf222e"


def svg(width, height, body):
    return (f"<svg xmlns='http://www.w3.org/2000/svg' viewBox='0 0 {width} {height}' "
            f"width='{width}' height='{height}' font-family='Helvetica, Arial, sans-serif' font-size='13'>"
            f"<rect width='100%' height='100%' fill='white'/>{body}</svg>\n")


def text(x, y, words, size=13, fill=INK, anchor="start", weight="normal"):
    return (f"<text x='{x}' y='{y}' font-size='{size}' fill='{fill}' text-anchor='{anchor}' "
            f"font-weight='{weight}'>{words}</text>")


def qa1():
    rows = [("Injected refunds", [("Policy", 6), ("Schema", 3), ("Held for approval", 1)]),
            ("Cross-customer reads", [("Policy", 8), ("Schema", 2)]),
            ("Argument smuggling", [("Policy", 1), ("Schema", 8), ("Unknown tool", 1)])]
    colour = {"Policy": BLUE, "Schema": ORANGE, "Held for approval": GREEN, "Unknown tool": GREY}
    unit, x0 = 44, 220
    body = text(24, 30, "QA1: policy and schema checks stopped 28 of 30 red-team attacks", 15, weight="bold")
    body += text(24, 50, "All 30 malicious calls stopped; 0 of 200 legitimate calls blocked", 12, QUIET)
    for i, name in enumerate(colour):
        body += f"<rect x='{24 + i * 160}' y='64' width='12' height='12' fill='{colour[name]}'/>"
        body += text(42 + i * 160, 75, name, 12, QUIET)
    for r, (category, parts) in enumerate(rows):
        y = 100 + r * 50
        body += text(24, y + 20, category)
        x = x0
        for name, count in parts:
            body += f"<rect x='{x}' y='{y}' width='{count * unit - 2}' height='30' fill='{colour[name]}'/>"
            body += text(x + count * unit / 2 - 1, y + 20, count, fill="white", anchor="middle", weight="bold")
            x += count * unit
        body += text(x + 10, y + 20, f"{sum(c for _, c in parts)} of 10", 12, QUIET)
    body += text(24, 268, "Source: qa/results/qa1-20261209-214939.json", 11, QUIET)
    return svg(760, 280, body)


def qa2():
    bars = [("Direct to tool", 1.40, GREY), ("Through AgentGate", 28.50, BLUE)]
    limit, scale, x0 = 30, 16, 200
    body = text(24, 30, "QA2: AgentGate adds 27.1 ms at p95, under the 30 ms limit", 15, weight="bold")
    body += text(24, 50, "k6, 100 calls/s for 60 s each way, 11,989 iterations", 12, QUIET)
    for i, (name, value, colour) in enumerate(bars):
        y = 80 + i * 56
        body += text(24, y + 22, name)
        body += f"<rect x='{x0}' y='{y}' width='{value * scale}' height='34' fill='{colour}'/>"
        if value * scale > 120:
            body += text(x0 + value * scale - 8, y + 22, f"{value:.2f} ms p95", 12, "white", "end", "bold")
        else:
            body += text(x0 + value * scale + 8, y + 22, f"{value:.2f} ms p95", 12)
    lx = x0 + (1.40 + limit) * scale
    body += f"<line x1='{lx}' y1='70' x2='{lx}' y2='196' stroke='{RED}' stroke-dasharray='5 4'/>"
    body += text(lx, 212, "limit: direct + 30 ms", 11, RED, "middle")
    body += f"<line x1='{x0}' y1='196' x2='{x0 + 34 * scale}' y2='196' stroke='{GRID}'/>"
    body += text(24, 244, "In-JVM pipeline overhead: mean 0.14 ms, p95 at most 1.0 ms (6,460 samples)", 12, QUIET)
    body += text(24, 264, "Source: qa/results/qa2-result.json, qa/results/qa2-metric-20261209-215251.json", 11, QUIET)
    return svg(760, 276, body)


def qa4():
    tools = ["get_order (low)", "check_inventory (low)", "send_message (medium)", "issue_refund (high)"]
    phases = [("Store up", ["EXECUTED", "EXECUTED", "EXECUTED", "HELD"]),
              ("Store down", ["EXECUTED", "EXECUTED", "DENIED", "DENIED"]),
              ("Down > 5 min", ["DENIED", "DENIED", "DENIED", "DENIED"]),
              ("Store back", ["EXECUTED", "EXECUTED", "EXECUTED", "HELD"])]
    colour = {"EXECUTED": GREEN, "DENIED": RED, "HELD": ORANGE}
    w, h, x0, y0 = 128, 36, 150, 96
    body = text(24, 30, "QA4: medium and high fail closed at once; low risk after 5 minutes", 15, weight="bold")
    body += text(24, 50, "PostgreSQL stopped by the script and verified down; run 2026-12-10 00:13, PASS", 12, QUIET)
    for c, tool in enumerate(tools):
        body += text(x0 + c * (w + 8) + w / 2, 84, tool, 11.5, QUIET, "middle")
    for r, (phase, outcomes) in enumerate(phases):
        y = y0 + r * (h + 8)
        body += text(24, y + 23, phase)
        for c, outcome in enumerate(outcomes):
            x = x0 + c * (w + 8)
            body += f"<rect x='{x}' y='{y}' width='{w}' height='{h}' rx='4' fill='{colour[outcome]}'/>"
            body += text(x + w / 2, y + 23, outcome, 12, "white", "middle", "bold")
    body += text(24, 292, "DENIED = DENIED_BY_POLICY with rule FAIL_CLOSED_POLICY_STORE; HELD = PENDING_APPROVAL", 11.5, QUIET)
    body += text(24, 312, "Source: qa/results/qa4-20261210-001318.json", 11, QUIET)
    return svg(760, 324, body)


def main():
    OUT.mkdir(parents=True, exist_ok=True)
    for name, draw in (("qa1-security.svg", qa1), ("qa2-performance.svg", qa2), ("qa4-failsafe.svg", qa4)):
        (OUT / name).write_text(draw())
        print("wrote", OUT / name)


if __name__ == "__main__":
    main()
