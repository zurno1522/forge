"""Reconcile the complete ST5d.2d.2 matrix and print counts by workload."""
import csv
from math import comb
from pathlib import Path
from typing import NamedTuple


class Trial(NamedTuple):
    hits: int
    stream: int
    seed: int
    horizon: int
    first: int
    choice: int
    rollouts: int
    dropped: int
    nanos: int

    def outcome(self):
        return self.choice, self.rollouts, self.dropped


POSITIONS = (2, 5, 6, 10)
STREAMS = range(40)
HORIZONS = (6, 20)
RULES = (2, 4, 0)


def load(path):
    rows = {}
    with path.open(newline="") as source:
        reader = csv.reader(source)
        if tuple(next(reader)) != Trial._fields:
            raise ValueError("Invalid trial columns")
        for values in reader:
            row = Trial(*map(int, values))
            key = row.hits, row.stream, row.horizon, row.first
            if key in rows:
                raise ValueError(f"Duplicate trial {key}")
            rows[key] = row
    expected = {(h, s, n, f) for h in POSITIONS for s in STREAMS for n in HORIZONS for f in RULES}
    if set(rows) != expected:
        raise ValueError(f"Missing or unexpected trials: {set(rows) ^ expected}")

    seeds = set()
    for key, row in rows.items():
        h, s, n, f = key
        reference = rows[h, s, n, 0]
        if row.seed != rows[h, s, 6, 0].seed:
            raise ValueError(f"Unmatched stream {key}")
        if row.choice not in (0, 1) or row.nanos <= 0:
            raise ValueError(f"Missing choice or time {key}")
        seeds.add(row.seed % (1 << 48))  # java.util.Random retains 48 seed bits.
        if row.dropped == -1:
            if row.rollouts != 2 * n or row.choice != reference.choice:
                raise ValueError(f"Unexplained change without pruning {key}")
        elif (not f or row.dropped not in (0, 1) or row.rollouts % 2
              or not 2 * f <= row.rollouts <= 2 * n):
            raise ValueError(f"Invalid elimination {key}")

        # With two options the first elimination ends the search.
        longer = rows[h, s, 20, f]
        if n == 6 and (row.dropped != -1 or longer.rollouts <= 12):
            if row.outcome() != longer.outcome():
                raise ValueError(f"Inconsistent early stop across horizons {key}")
        if f == 2 and (row.dropped == -1 or row.rollouts >= 8):
            if row.outcome() != rows[h, s, n, 4].outcome():
                raise ValueError(f"Different result before rules diverged {key}")
    if len(seeds) != len(POSITIONS) * len(STREAMS):
        raise ValueError("Repeated random stream")
    return rows


def compare(rows, positions, horizon, first):
    group = [rows[h, s, horizon, first] for h in positions for s in STREAMS]
    agreement = sum(a.choice == b.choice for a, b in zip(group[::2], group[1::2]))
    changes = sum(r.choice != rows[r.hits, r.stream, horizon, 0].choice for r in group)
    return (agreement, len(group) // 2, changes, len(group),
            sum(r.dropped != -1 for r in group), sum(r.rollouts for r in group),
            round(sum(r.nanos for r in group) / 1e9, 3))


def pairing_sensitivity(rows, horizon, first):
    """Expected fraction of matches if we randomly re-pair within each position."""
    total = len(STREAMS)
    matches = 0
    for hits in POSITIONS:
        count = sum(rows[hits, s, horizon, first].choice for s in STREAMS)
        matches += comb(count, 2) + comb(total - count, 2)
    return matches / (len(POSITIONS) * comb(total, 2))


if __name__ == "__main__":
    data = load(Path(__file__).with_name("trials.csv"))
    print("hits horizon first agreed pairs changed searches pruned rollouts seconds")
    for n in HORIZONS:
        for f in RULES:
            for hits in POSITIONS:
                print(hits, n, f, *compare(data, [hits], n, f))
            print("all", n, f, *compare(data, POSITIONS, n, f))
    print("horizon first expectedAgreementUnderRandomPairing")
    for n in HORIZONS:
        for f in RULES:
            print(n, f, f"{pairing_sensitivity(data, n, f):.2%}")
