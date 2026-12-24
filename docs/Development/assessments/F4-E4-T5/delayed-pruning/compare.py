"""Reconcile the ST5d.2d.2 or ST5d.2d.3 matrix and print counts by workload."""
import argparse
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


class Study(NamedTuple):
    filename: str
    positions: tuple
    horizons: tuple


INITIAL = Study("trials.csv", (2, 5, 6, 10), (6, 20))
SENSITIVE = Study("sensitive.csv", (5, 6), (20, 50))
STREAMS = range(40)
RULES = (2, 4, 0)


def load(path, study=INITIAL):
    short, longer_cap = study.horizons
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
    expected = {(h, s, n, f) for h in study.positions for s in STREAMS for n in study.horizons for f in RULES}
    if set(rows) != expected:
        raise ValueError(f"Missing or unexpected trials: {set(rows) ^ expected}")

    seeds = set()
    for key, row in rows.items():
        h, s, n, f = key
        reference = rows[h, s, n, 0]
        if row.seed != rows[h, s, short, 0].seed:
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
        longer = rows[h, s, longer_cap, f]
        if n == short and (row.dropped != -1 or longer.rollouts <= 2 * short):
            if row.outcome() != longer.outcome():
                raise ValueError(f"Inconsistent early stop across horizons {key}")
        if f == 2 and (row.dropped == -1 or row.rollouts >= 8):
            if row.outcome() != rows[h, s, n, 4].outcome():
                raise ValueError(f"Different result before rules diverged {key}")
    if len(seeds) != len(study.positions) * len(STREAMS):
        raise ValueError("Repeated random stream")
    return rows


def compare(rows, positions, horizon, first):
    group = [rows[h, s, horizon, first] for h in positions for s in STREAMS]
    agreement = sum(a.choice == b.choice for a, b in zip(group[::2], group[1::2]))
    changes = sum(r.choice != rows[r.hits, r.stream, horizon, 0].choice for r in group)
    return (agreement, len(group) // 2, changes, len(group),
            sum(r.dropped != -1 for r in group), sum(r.rollouts for r in group),
            round(sum(r.nanos for r in group) / 1e9, 3))


def pairing_sensitivity(rows, horizon, first, positions):
    """Expected fraction of matches if we randomly re-pair within each position."""
    total = len(STREAMS)
    matches = 0
    for hits in positions:
        count = sum(rows[hits, s, horizon, first].choice for s in STREAMS)
        matches += comb(count, 2) + comb(total - count, 2)
    return matches / (len(positions) * comb(total, 2))


def report(data, study):
    print("hits horizon first agreed pairs changed searches pruned rollouts seconds")
    for n in study.horizons:
        for f in RULES:
            for hits in study.positions:
                print(hits, n, f, *compare(data, [hits], n, f))
            print("all", n, f, *compare(data, study.positions, n, f))
    print("hits first switchesAcrossCaps lowCapCompany highCapCompany")
    low, high = study.horizons
    for h in study.positions:
        for f in RULES:
            a = [data[h, s, low, f].choice for s in STREAMS]
            b = [data[h, s, high, f].choice for s in STREAMS]
            print(h, f, sum(x != y for x, y in zip(a, b)), sum(a), sum(b))
    print("horizon first toBaloth toCompany expectedAgreementUnderRandomPairing")
    for n in study.horizons:
        for f in RULES:
            changed = [r.choice for r in data.values() if r.horizon == n and r.first == f
                       and r.choice != data[r.hits, r.stream, n, 0].choice]
            print(n, f, changed.count(0), changed.count(1),
                  f"{pairing_sensitivity(data, n, f, study.positions):.2%}")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--sensitive", action="store_true", help="check the fresh 20/50-round study")
    args = parser.parse_args()
    study = SENSITIVE if args.sensitive else INITIAL
    data = load(Path(__file__).with_name(study.filename), study)
    if args.sensitive:
        prior = load(Path(__file__).with_name(INITIAL.filename))
        # Random uses the low 48 bits even when the input is a Java long.
        if {r.seed % (1 << 48) for r in prior.values()} & {r.seed % (1 << 48) for r in data.values()}:
            raise ValueError("Overlapping random streams between studies")
    report(data, study)
