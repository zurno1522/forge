"""Matched one- versus six-round sensitivity on the same guarded study boards."""
from itertools import chain
import json
from pathlib import Path

from repeatability import checked, choice, read


def sensitivity(short, deep):
    rows = list(zip(map(choice, short), map(choice, deep), strict=True))
    matched = [(x, y) for x, y in rows if x is not None and y is not None]
    result = dict(streams=len(rows), matched=len(matched),
                  overrideToBaseline=sum(x == 1 and y == 0 for x, y in matched),
                  baselineToOverride=sum(x == 0 and y == 1 for x, y in matched),
                  bothOverride=sum(x == y == 1 for x, y in matched))
    for i, label in enumerate(("one", "six")):
        picks = [r[i] for r in rows]
        pairs = [(x, y) for x, y in zip(picks[::2], picks[1::2], strict=True)
                 if x is not None and y is not None]
        result[label] = dict(compared=sum(v is not None for v in picks),
                             overrides=picks.count(1), both=len(pairs),
                             agree=sum(x == y for x, y in pairs),
                             bothOverride=sum(x == y == 1 for x, y in pairs))
    return result


def report():
    base = Path(__file__).parent
    # Check effective seed separation from the preceding budget comparison too.
    index = checked(chain(read(base / "observations.jsonl.gz"), read(base / "depth.jsonl.gz")), (1, 2, 3, 4))

    def calls(hits, condition):
        return [index[r, s, hits, condition] for r in (3, 4) for s in range(8)]

    return {hits: sensitivity(calls(hits, 0), calls(hits, 1)) for hits in (6, 10)}


if __name__ == "__main__":
    print(json.dumps(report(), indent=2))
