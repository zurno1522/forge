"""Check fixed decisions across VMs before comparing paired collector costs."""
from pathlib import Path
from statistics import median
import sys


def compare(lines):
    samples = {}
    signatures = {}
    for line in lines:
        vm, tag, *fields = line.split()
        seed, life, order, enabled, free, blocks, draw, requests, visits, nanos = map(int, fields)
        key = vm, seed, life, order
        active = vm == "study" and (seed + order) % 2
        if (vm not in ("stock", "study") or tag != "COST" or seed not in range(12)
                or life not in (2, 20) or order not in (0, 1) or enabled != active or key in samples):
            raise ValueError("wrong or duplicate recording condition")
        if (nanos <= 0 or free not in range(8) or blocks not in range(8) or free & blocks
                or (active and not 0 < requests <= visits) or (not active and (requests or visits))):
            raise ValueError("invalid workload")
        result = free, blocks, draw
        if signatures.setdefault((seed, life), result) != result:
            raise ValueError(f"changed decision or random stream at {seed}, {life}")
        samples[key] = nanos
    if len(samples) != 96:
        raise ValueError("incomplete cost matrix")
    for life in (2, 20):
        for vm in ("stock", "study"):
            off = [samples[vm, seed, life, seed % 2] for seed in range(12)]
            on = [samples[vm, seed, life, 1 - seed % 2] for seed in range(12)]
            delta = [(b - a) / 1e6 for a, b in zip(off, on)]
            ratios = [100 * (b / a - 1) for a, b in zip(off, on)]
            print(life, vm, "medians ms", median(off) / 1e6, median(on) / 1e6,
                  "delta ms", median(delta), min(delta), max(delta),
                  "percent", median(ratios), min(ratios), max(ratios))
    return signatures


if __name__ == "__main__":
    path = Path(sys.argv[1]) if len(sys.argv) > 1 else Path(__file__).with_name("cost.txt")
    compare(path.read_text().splitlines())
