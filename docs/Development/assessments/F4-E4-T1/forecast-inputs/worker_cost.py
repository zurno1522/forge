"""Join one serial native worker per marker pair before estimating recording cost."""
from dataclasses import dataclass
from itertools import product
from pathlib import Path
from statistics import median
import sys

from reconcile import combat_timing

GAMES = ("MAIN", "COPY")
VMS = ("stock", "study")
SEEDS = range(-4, 12)


@dataclass(frozen=True)
class Sample:
    duration: int
    draw: int
    cpu: int = 0
    wall: int = 0


def compare(lines, *, cpu=False):
    pending = worker = None
    results = {}
    draws = {}
    expected = set(product(VMS, SEEDS, GAMES, range(2)))
    for line in lines:
        if line.startswith(b"WORKER_BEGIN "):
            _, vm, seed, game, order, flag = line.decode("ascii").split()
            key = vm, int(seed), game, int(order)
            if pending or key not in expected or key in results:
                raise ValueError("wrong, overlapping or duplicate window")
            active = vm == "study" and (int(seed) + int(order)) % 2 == 1
            if flag != str(active).lower():
                raise ValueError("wrong recording order")
            pending = key
        elif line.startswith(combat_timing.PREFIX):
            if not pending or worker:
                raise ValueError("ambiguous worker")
            worker = combat_timing.parse(line)
            if (worker.game != pending[2] or worker.turn != 5 or worker.elapsed <= 0
                    or (worker.wait, worker.outcome) != ("RETURNED", "RETURNED")
                    or (worker.calls, worker.empty, worker.aborted) != (3, 2, 0)):
                raise ValueError(f"worker conditions changed {pending}")
        elif line.startswith(b"WORKER_END "):
            _, vm, seed, game, order, *fields = line.decode("ascii").split()
            if not worker or pending != (vm, int(seed), game, int(order)):
                raise ValueError("missing worker or mismatched completion")
            draw, lookups, computed, trials, nanos, *clocks = map(int, fields)
            if len(clocks) != (2 if cpu else 0):
                raise ValueError("wrong callback clock mode")
            if cpu:
                used, elapsed = clocks
                if not (0 < used <= elapsed <= worker.duration and max(nanos, worker.elapsed) <= elapsed):
                    raise ValueError(f"inconsistent callback clocks {pending}")
            if active:
                if (lookups, computed, trials) != (6, 3, 1) or not worker.elapsed <= nanos <= worker.duration:
                    raise ValueError(f"prediction work or timing disagrees {pending}")
            elif any((lookups, computed, trials, nanos)):
                raise ValueError("unexpected recording")
            if draws.setdefault((int(seed), game), draw) != draw:
                raise ValueError(f"worker randomness changed {pending}")
            results[pending] = Sample(worker.duration, draw, *clocks)
            pending = worker = None
    if pending or results.keys() != expected:
        raise ValueError("incomplete worker comparison")
    return results


def reverse_repeat(lines, reference):
    first = compare(reference)
    second = compare(lines, cpu=True)
    for rows, vms in ((first, ("study", "stock")), (second, ("stock", "study"))):
        expected = [(vm, seed, GAMES[(seed + i) % 2], order)
                    for vm, seed, i, order in product(vms, SEEDS, range(2), range(2))]
        if list(rows) != expected:
            raise ValueError("expected alternating boards, study-first then stock-first")
    for key in first:
        if second[key].draw != first[key].draw:
            raise ValueError(f"CPU replay changed randomness {key}")
    return second


def report(results, metric="duration"):
    for vm, game in product(VMS, GAMES):
        off = [getattr(results[vm, seed, game, seed % 2], metric) for seed in range(12)]
        on = [getattr(results[vm, seed, game, 1 - seed % 2], metric) for seed in range(12)]
        delta = [(b - a) / 1e6 for a, b in zip(off, on)]
        print(metric, vm, game, "medians ms", median(off) / 1e6, median(on) / 1e6,
              "paired delta ms (median/min/max)", median(delta), min(delta), max(delta))


if __name__ == "__main__":
    import argparse

    parser = argparse.ArgumentParser()
    parser.add_argument("path", type=Path, nargs="?", default=Path(__file__).with_name("worker-cost.txt"))
    parser.add_argument("--cpu", type=Path)
    args = parser.parse_args()
    reference = args.path.read_bytes().splitlines()
    if args.cpu:
        rows = reverse_repeat(args.cpu.read_bytes().splitlines(), reference)
        for metric in ("duration", "wall", "cpu"):
            report(rows, metric)
    else:
        report(compare(reference))
