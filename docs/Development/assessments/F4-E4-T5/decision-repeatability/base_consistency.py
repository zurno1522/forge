"""Compare warmed 750 and 1500 ms searches, matched to ST5e.4b.5 by seed and board."""
from collections import Counter
import json
from pathlib import Path

from repeatability import TURN_CELLS, checked, choice, read
from turn_consistency import agreement, changes


def paired_inputs(previous, current):
    """Check the full trace order, including excluded warm-up calls."""
    previous, current = list(previous), list(current)
    old = checked(previous, (5, 6))
    new = checked(current, (7, 8))
    seeds = {(r["run"], r["stream"], r["hits"]): r["seed"] for r in previous}
    for r in current:
        if r["stream"] >= 0 and r["seed"] != seeds[r["run"] - 2, r["stream"], r["hits"]]:
            raise ValueError("recorded board and random stream differ from turn trial")
    return old, new


def contrast(before, after):
    low, high = list(map(choice, before)), list(map(choice, after))
    differences = [dict(run=7 + i // 8, stream=i % 8, before=a, after=b,
                        roundsBefore=before[i]["pairedRounds"], roundsAfter=after[i]["pairedRounds"])
                   for i, (a, b) in enumerate(zip(low, high, strict=True)) if a != b]
    return dict(**changes(low, high), differences=differences)


def report():
    root = Path(__file__).parent
    old, new = paired_inputs(read(root / "turns.jsonl.gz"), read(root / "base.jsonl.gz"))
    reference = TURN_CELLS.index((1500, 4000))
    result = []
    for hits in (6, 10):
        for offset in (0, 2):
            row = dict(hits=hits, priorMs=0 if offset == 0 else 1500)
            lower, higher = [[new[r, s, hits, offset + step] for r in (7, 8) for s in range(8)]
                             for step in (0, 1)]
            for key, calls in (("750", lower), ("1500", higher)):
                row[key] = dict(**agreement(list(map(choice, calls))),
                                rounds=Counter(c["pairedRounds"] for c in calls if choice(c) is not None))
            row["acrossRequests"] = contrast(lower, higher)
            if offset:
                archived = [old[r, s, hits, reference] for r in (5, 6) for s in range(8)]
                row["previousToWarmed750"] = contrast(archived, lower)
            result.append(row)
    return result


if __name__ == "__main__":
    print(json.dumps(report(), indent=2))
