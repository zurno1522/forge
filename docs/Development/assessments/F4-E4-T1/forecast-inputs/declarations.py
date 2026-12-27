"""Validate the entire fixed payment and random-stream comparison before reporting elapsed time."""
from itertools import product
from pathlib import Path
from statistics import median
import sys

POLICIES = ("baseline", "bypass", "refresh", "clear")
COSTS = ("FREE", "SHORT", "PAID")
BOARDS = ("false", "true")
SEEDS = range(12)


def compare(lines):
    expected = set(product(POLICIES, SEEDS, COSTS, BOARDS))
    times = {}
    streams = {}
    for line in lines:
        tag, policy, seed, cost, changed, target, tapped, draw, nanos = line.split()
        key = policy, int(seed), cost, changed
        if tag != "DECLARATION" or key not in expected or key in times or int(nanos) <= 0:
            raise ValueError(f"invalid or repeated declaration {key}")
        wanted = "RECIPIENT" if changed == "true" and policy != "baseline" else "OLD"
        if target != ("NONE" if cost == "SHORT" else wanted) or int(tapped) != (2 if cost == "PAID" else 0):
            raise ValueError(f"wrong attack or payment {key}")
        # The clear control is the reference for a fresh calculation. Keep warm-cache
        # divergence visible even when the actual declaration matches.
        group = policy == "baseline", *key[1:]
        if streams.setdefault(group, int(draw)) != int(draw):
            raise ValueError(f"random stream diverged {key}")
        times[key] = int(nanos)
    if times.keys() != expected:
        raise ValueError(f"missing {len(expected - times.keys())} declarations")
    drift = {(s, c, b) for s, c, b in product(SEEDS, COSTS, BOARDS)
             if streams[True, s, c, b] != streams[False, s, c, b]}
    return times, drift


def report(times, drift):
    for changed in BOARDS:
        print("changed", changed, "next draw differs from baseline",
              sum(b == changed for _, _, b in drift), "of", len(SEEDS) * len(COSTS))
        for cost in COSTS:
            base = [times["baseline", s, cost, changed] for s in SEEDS]
            for policy in POLICIES:
                sample = [times[policy, s, cost, changed] for s in SEEDS]
                delta = [(t - b) / 1e6 for t, b in zip(sample, base)]
                print(changed, cost, policy, "median ms", round(median(sample) / 1e6, 3),
                      "paired delta ms (median/min/max)", *(round(x, 3) for x in (median(delta), min(delta), max(delta))))


if __name__ == "__main__":
    path = Path(sys.argv[1]) if len(sys.argv) > 1 else Path(__file__).with_name("declarations.txt")
    report(*compare(path.read_text().splitlines()))
