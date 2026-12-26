"""ST5d.2d.4. Reconcile the unpruned paired scores and replay a fixed 20-round screen."""
import argparse
import csv
import re
from math import comb, sqrt
from pathlib import Path
from statistics import mean, stdev
from typing import NamedTuple

from compare import SENSITIVE, STREAMS, Trial, load

HERE = Path(__file__).parent
COLUMNS = ("hits", "stream", "seed", "horizon", "baloth", "company")
BONUS = 80
SHORT, LONG = SENSITIVE.horizons


class Assessment(NamedTuple):
    choice: int
    gap: float
    group: str
    veto: bool


def assess(differences, *, bonus=BONUS):
    """Two approved options only. Each difference is Company minus Baloth on one common draw."""
    n = len(differences)
    if n < 2:
        raise ValueError("Need paired rounds")
    gap = mean(differences) - bonus
    wins = sum(d > bonus // 4 for d in differences)
    losses = sum(d < -bonus // 4 for d in differences)
    never_worse = n >= 3 and not losses and wins >= 1
    veto = gap > 0 and wins * 2 <= n and not never_worse
    if abs(gap) <= 25:
        group = "close"
    elif not veto and abs(gap) - 1.5 * stdev(differences) / sqrt(n) > 25:
        group = "separated"
    else:
        group = "uncertain"
    return Assessment(int(gap > 0 and not veto), gap, group, veto)


def trace_rows(lines, trials):
    """Consume one merged TestNG log. Keep only the two final arrays and their trial keys."""
    arrays = []
    choice = None
    passed = False
    for line in lines:
        line = line.strip()
        if passed and line.startswith(("[flatmc MAIN]", "TRIAL ", "Total tests run:")):
            raise ValueError("Unexpected data after TestNG summary")
        if line.startswith("[flatmc MAIN] =>"):
            if choice is not None or len(arrays) != 2:
                raise ValueError("Unexpected decision")
            choice = {"kept-heuristic": 0, "override": 1}[line.split()[3]]
        elif line.startswith("[flatmc MAIN]"):
            match = re.fullmatch(r"\[flatmc MAIN\] (.+): n=(\d+) mean=(-?\d+) values=\[([0-9, -]+)\]", line)
            if not match or len(arrays) >= 2 or choice is not None:
                raise ValueError("Unexpected score line")
            name, count, average, values = match.groups()
            if not name.startswith(("Rumbling Baloth", "Look at the top six cards")[len(arrays)]):
                raise ValueError("Unmatched option order")
            scores = tuple(map(int, values.split(",")))
            if len(scores) != int(count):
                raise ValueError("Score count mismatch")
            total = sum(scores)
            if int(average) != (1 if total >= 0 else -1) * (abs(total) // len(scores)):
                raise ValueError("Score mean mismatch")
            arrays.append(scores)
        elif line.startswith("TRIAL "):
            row = Trial(*map(int, line[6:].split(",")))
            saved = trials[row.hits, row.stream, row.horizon, 0]
            if (row[:-1] != saved[:-1] or row.nanos <= 0 or choice != row.choice
                    or any(len(a) != row.horizon for a in arrays)):
                raise ValueError("Unmatched trial")
            yield (*row[:4], *(" ".join(map(str, scores)) for scores in arrays))
            arrays, choice = [], None
        elif line.startswith("Total tests run:"):
            if line != "Total tests run: 1, Passes: 1, Failures: 0, Skips: 0":
                raise ValueError("Probe failed or skipped")
            passed = True
    if arrays or choice is not None or not passed:
        raise ValueError("Incomplete probe")


def reconcile(records, trials, *, bonus=BONUS):
    scores = {}
    for hits, stream, seed, horizon, baloth, company in records:
        h, s, n = int(hits), int(stream), int(horizon)
        key = h, s, n
        saved = trials.get((*key, 0))
        arrays = tuple(tuple(map(int, a.split())) for a in (baloth, company))
        if key in scores or not saved or saved.seed != int(seed) or any(len(a) != n for a in arrays):
            raise ValueError(f"Duplicate or unmatched scores {key}")
        scores[key] = arrays
    if set(scores) != {key[:3] for key in trials if key[3] == 0}:
        raise ValueError("Incomplete score matrix")
    result = {}
    for (h, s, n), arrays in scores.items():
        if n == LONG and tuple(a[:SHORT] for a in arrays) != scores[h, s, SHORT]:
            raise ValueError(f"Different paired prefix at {(h, s)}")
        differences = [c - b for b, c in zip(*arrays)]
        if assess(differences).choice != trials[h, s, n, 0].choice:
            raise ValueError(f"Choice disagrees with picker at {(h, s, n)}")
        result[h, s, n] = assess(differences, bonus=bonus)
    return result


def budget(early, rule):
    if rule == "20" or (rule == "screen" and early.group == "separated"):
        return SHORT
    if rule in ("screen", "50"):
        return LONG
    raise ValueError("Unknown stopping rule")


def report(data):
    for hits in SENSITIVE.positions:
        pairs = [(data[hits, s, SHORT], data[hits, s, LONG]) for s in STREAMS]
        print("hits group count toBaloth toCompany laterClose laterUncertain laterSeparated")
        for group in ("close", "uncertain", "separated"):
            subset = [(a, b) for a, b in pairs if a.group == group]
            switches = [b for a, b in subset if a.choice != b.choice]
            print(hits, group, len(subset), *(sum(b.choice == c for b in switches) for c in (0, 1)),
                  *(sum(b.group == g for b in switches) for g in ("close", "uncertain", "separated")))
        print("hits rule agreements rePaired toCompany veto rollouts differsFrom50")
        for rule in ("20", "screen", "50"):
            caps = [budget(a, rule) for a, _ in pairs]
            selected = [data[hits, s, n] for s, n in zip(STREAMS, caps)]
            choices = [x.choice for x in selected]
            matches = sum(a == b for a, b in zip(choices[::2], choices[1::2]))
            k, n = sum(choices), len(choices)
            expected = (comb(k, 2) + comb(n - k, 2)) / comb(n, 2)
            work = 2 * sum(caps)
            print(hits, rule, matches, f"{expected:.2%}", k, sum(x.veto for x in selected), work,
                  sum(x.choice != b.choice for x, (_, b) in zip(selected, pairs)))


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--trace", type=Path, help="verify a new trace against the saved paired scores")
    args = parser.parse_args()
    trials = load(HERE / SENSITIVE.filename, SENSITIVE)
    with (HERE / "scores.csv").open(newline="") as source:
        reader = csv.reader(source)
        if tuple(next(reader)) != COLUMNS:
            raise ValueError("Unexpected score columns")
        saved = list(reader)
    data = reconcile(saved, trials)
    if args.trace:
        with args.trace.open() as source:
            replay = list(trace_rows(source, trials))
        reconcile(replay, trials)
        if sorted(tuple(map(str, row)) for row in replay) != sorted(map(tuple, saved)):
            raise ValueError("Replay values changed")
    report(data)
