"""ST5e.5d.1. Compare short decisions with a separate block of later paired samples."""
from collections import Counter
import csv

from compare import SENSITIVE, load
from margins import BONUS, COLUMNS, HERE, LONG, assess, reconcile


def split_choices(differences):
    if len(differences) != LONG:
        raise ValueError("expected one complete long stream")
    first = differences[0]
    early = dict(alwaysKeep=0, alwaysOverride=1, one=int(first >= 2 * BONUS),
                 meanOne=int(first > BONUS), six=assess(differences[:6]).choice)
    return early, assess(differences[6:]).choice


def counts(records, trials):
    # The archived short rows are prefixes. Check both horizons, then count each stream once.
    records = list(records)
    reconcile(records, trials)
    result = Counter()
    for hits, _, _, horizon, baloth, company in records:
        if int(horizon) == LONG:
            differences = [int(c) - int(b) for b, c in zip(baloth.split(), company.split(), strict=True)]
            early, later = split_choices(differences)
            for rule, pick in early.items():
                result[int(hits), rule, pick, later] += 1
    return result


def report():
    with (HERE / "scores.csv").open(newline="") as source:
        reader = csv.reader(source)
        if tuple(next(reader)) != COLUMNS:
            raise ValueError("Unexpected score columns")
        result = counts(reader, load(HERE / SENSITIVE.filename, SENSITIVE))
    print("hits rule keepKeep keepOverride overrideKeep overrideOverride matches")
    for hits in SENSITIVE.positions:
        for rule in ("alwaysKeep", "alwaysOverride", "one", "meanOne", "six"):
            cells = [result[hits, rule, a, b] for a in (0, 1) for b in (0, 1)]
            print(hits, rule, *cells, cells[0] + cells[3])


if __name__ == "__main__":
    report()
