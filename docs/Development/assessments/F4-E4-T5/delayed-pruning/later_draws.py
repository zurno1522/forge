"""ST5e.5d.1. Compare short decisions with a separate block of later paired samples."""
from collections import Counter
import argparse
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


def contrasts(differences):
    initial, extended = split_choices(differences)
    repeat_one = int(differences[6] >= 2 * BONUS)
    repeat_six = assess(differences[6:12]).choice
    later = assess(differences[6:20]).choice
    return dict(oneRepeat=(initial["one"], repeat_one), oneLater=(initial["one"], later),
                sixRepeat=(initial["six"], repeat_six), sixLater=(initial["six"], later),
                laterExtended=(later, extended))


def counts(records, trials, split=False):
    # The archived short rows are prefixes. Check both horizons, then count each stream once.
    records = list(records)
    reconcile(records, trials)
    result = Counter()
    for hits, _, _, horizon, baloth, company in records:
        if int(horizon) == LONG:
            differences = [int(c) - int(b) for b, c in zip(baloth.split(), company.split(), strict=True)]
            if split:
                pairs = contrasts(differences)
            else:
                early, later = split_choices(differences)
                pairs = {rule: (pick, later) for rule, pick in early.items()}
            for rule, (pick, reference) in pairs.items():
                result[int(hits), rule, pick, reference] += 1
    return result


def report(split=False):
    with (HERE / "scores.csv").open(newline="") as source:
        reader = csv.reader(source)
        if tuple(next(reader)) != COLUMNS:
            raise ValueError("Unexpected score columns")
        result = counts(reader, load(HERE / SENSITIVE.filename, SENSITIVE), split)
    if split:
        print("hits contrast keepKeep keepOverride overrideKeep overrideOverride alwaysKeep alwaysOverride")
        for h, name in sorted({key[:2] for key in result}):
            a, b, c, d = (result[h, name, i, j] for i in (0, 1) for j in (0, 1))
            print(h, name, a, b, c, d, a + c, b + d)
        return
    print("hits rule keepKeep keepOverride overrideKeep overrideOverride matches")
    for hits in SENSITIVE.positions:
        for rule in ("alwaysKeep", "alwaysOverride", "one", "meanOne", "six"):
            cells = [result[hits, rule, a, b] for a in (0, 1) for b in (0, 1)]
            print(hits, rule, *cells, cells[0] + cells[3])


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--split", action="store_true", help="check the proposed 20-round split")
    report(parser.parse_args().split)
