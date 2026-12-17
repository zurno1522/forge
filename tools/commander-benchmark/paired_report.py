"""Compare paired block intervals for a fixed development schedule."""
import argparse
from collections import Counter
import json
import math
from pathlib import Path
from statistics import stdev

from report import analyze, classify, collect_attempts
from schedule import build_schedule, load_json


# Fixed before seeing the results. Average the evidence across all fractions.
FRACTIONS = (0.95, 0.75, 0.5, 0.25, 0.125, 0.0625, 0.03125, 0.015625)


def lower_bound(values, alpha):
    """Invert one side of a bounded-mean test, allocating alpha/2 to this tail."""
    counts = Counter(values)
    threshold = math.log(2 * len(FRACTIONS)) - math.log(alpha)
    # For m > -1 each factor is positive and nonincreasing in m. At the
    # sample mean, AM-GM bounds each product by one. Round outwards.
    low, high = -1.0, sum(values) / len(values)
    for _ in range(40):
        m = (low + high) / 2
        if m == low or m == high:
            break
        ratios = [((x - m) / (1 + m), n) for x, n in counts.items()]
        logs = [sum(n * math.log1p(f * r) for r, n in ratios) for f in FRACTIONS]
        largest = max(logs)
        if largest + math.log(sum(math.exp(v - largest) for v in logs)) >= threshold:
            low = m
        else:
            high = m
    return low


def paired_interval(lower, upper, alpha):
    """Every seed contributes both endpoints, including fully unknown blocks."""
    if (not lower or len(lower) != len(upper) or type(alpha) not in (float, int) or not 0 < alpha < 1
            or any(not -1 <= a <= b <= 1 for a, b in zip(lower, upper))):
        raise ValueError("expected ordered block endpoints in [-1,1] and alpha in (0,1)")
    return [lower_bound(lower, alpha), -lower_bound([-x for x in upper], alpha)]


def compare(plan, results, alpha):
    # Use the same identity, duplicate and disposition checks as the V1 report.
    baseline = analyze(plan, results, alpha)
    rows = {r["id"]: r for r in results["attempts"]}
    lower, upper = [0.0] * baseline["blocks"], [0.0] * baseline["blocks"]
    for slot in build_schedule(plan)["slots"]:
        row = rows.get(slot["id"])
        score = classify(row, slot["focalSeat"]) if row else "unknown"
        block = slot["block"]
        sign = 1 if slot["arm"] == "candidate" else -1
        if score == "win":
            lower[block] += sign / 4
            upper[block] += sign / 4
        elif score == "unknown":
            if sign > 0:
                upper[block] += 0.25
            else:
                lower[block] -= 0.25
    return {"version": "COMMANDER_PAIRED_REVIEW_V1", "baseline": baseline,
            "completeBlocks": sum(a == b for a, b in zip(lower, upper)),
            "endpointSampleSD": [stdev(xs) if len(xs) > 1 else None for xs in (lower, upper)],
            "mixtureInterval": paired_interval(lower, upper, alpha),
            "blockEndpoints": list(zip(lower, upper))}


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("plan", type=Path)
    parser.add_argument("dispositions", type=Path)
    parser.add_argument("--alpha", type=float, required=True)
    args = parser.parse_args()
    try:
        plan = load_json(args.plan)
        source = args.dispositions
        results = collect_attempts(plan, source) if source.is_dir() else load_json(source)
        print(json.dumps(compare(plan, results, args.alpha), indent=2, allow_nan=False))
    except (KeyError, TypeError, OSError, ValueError) as error:
        parser.exit(2, f"{error}\n")
