"""Check disjoint replicate pairs and same-stream changes under increasing controller allowances."""
from itertools import chain
import json
from pathlib import Path

from repeatability import TURN_CELLS, checked, choice, read


def agreement(picks):
    pairs = [(a, b) for a, b in zip(picks[::2], picks[1::2], strict=True)
             if a is not None and b is not None]
    return dict(searches=len(picks), scored=sum(p is not None for p in picks), overrides=picks.count(1),
                eligible=len(pairs), agree=sum(a == b for a, b in pairs),
                bothOverride=sum(a == b == 1 for a, b in pairs))


def changes(lower, higher):
    pairs = list(zip(lower, higher, strict=True))
    matched = [(a, b) for a, b in pairs if a is not None and b is not None]
    return dict(matched=len(matched), toOverride=matched.count((0, 1)), toBaseline=matched.count((1, 0)),
                gained=sum(a is None and b is not None for a, b in pairs),
                lost=sum(a is not None and b is None for a, b in pairs),
                neither=pairs.count((None, None)))


def report():
    base = Path(__file__).parent
    paths = ("observations.jsonl.gz", "depth.jsonl.gz", "turns.jsonl.gz")
    index = checked(chain.from_iterable(read(base / name) for name in paths), range(1, 7))
    rows = []
    for hits in (6, 10):
        previous = {}
        for n, (prior, allowance) in enumerate(TURN_CELLS):
            calls = [index[run, stream, hits, n] for run in (5, 6) for stream in range(8)]
            picks = list(map(choice, calls))
            row = dict(hits=hits, priorMs=prior, turnMs=allowance, **agreement(picks))
            if prior in previous:
                before = previous[prior]
                row["vsPreviousSecond"] = changes(list(map(choice, before)), picks)
                row["differences"] = [
                    dict(run=5 + i // 8, stream=i % 8, before=choice(a), after=choice(b),
                         roundsBefore=a["pairedRounds"], roundsAfter=b["pairedRounds"])
                    for i, (a, b) in enumerate(zip(before, calls, strict=True)) if choice(a) != choice(b)]
            previous[prior] = calls
            rows.append(row)
    return rows


if __name__ == "__main__":
    print(json.dumps(report(), indent=2))
