"""Join one serial native worker per marker pair before estimating recording cost."""
from itertools import product
from pathlib import Path
from statistics import median
import sys

from reconcile import combat_timing

GAMES = ("MAIN", "COPY")
VMS = ("stock", "study")
SEEDS = range(-4, 12)


def compare(lines):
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
            draw, lookups, computed, trials, nanos = map(int, fields)
            if active:
                if (lookups, computed, trials) != (6, 3, 1) or not worker.elapsed <= nanos <= worker.duration:
                    raise ValueError(f"prediction work or timing disagrees {pending}")
            elif any((lookups, computed, trials, nanos)):
                raise ValueError("unexpected recording")
            if draws.setdefault((int(seed), game), draw) != draw:
                raise ValueError(f"worker randomness changed {pending}")
            results[pending] = worker
            pending = worker = None
    if pending or results.keys() != expected:
        raise ValueError("incomplete worker comparison")
    return results


def report(results):
    for vm, game in product(VMS, GAMES):
        off = [results[vm, seed, game, seed % 2].duration for seed in range(12)]
        on = [results[vm, seed, game, 1 - seed % 2].duration for seed in range(12)]
        delta = [(b - a) / 1e6 for a, b in zip(off, on)]
        print(vm, game, "medians ms", median(off) / 1e6, median(on) / 1e6,
              "paired delta ms (median/min/max)", median(delta), min(delta), max(delta))


if __name__ == "__main__":
    path = Path(sys.argv[1]) if len(sys.argv) > 1 else Path(__file__).with_name("worker-cost.txt")
    report(compare(path.read_bytes().splitlines()))
