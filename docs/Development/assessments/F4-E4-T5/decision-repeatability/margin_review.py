"""Attribute switches on the two fixed spell boards. Never ingest arbitrary game traces."""
from collections import Counter
from itertools import chain
import json
from pathlib import Path
import re
import sys

from repeatability import checked, choice, read

BASE = Path(__file__).parent
RUNS = (3, 4)


def stages(deltas):
    """Company minus Baloth in sampling order, with the study's default 80 bonus."""
    if len(deltas) != 6 or any(type(v) is not int for v in deltas):
        raise ValueError("expected six integer score differences")
    wins = sum(v > 20 for v in deltas)
    never_worse = min(deltas) >= -20 and wins > 0
    higher_mean = sum(deltas) > 6 * 80
    return (deltas[0] >= 160, deltas[0] > 80, higher_mean,
            higher_mean and (wins > 3 or never_worse))


def extract(root, retained):
    rows = list(chain.from_iterable(read(root / str(r) / "rows.jsonl") for r in RUNS))
    replay = checked(rows, RUNS)
    result = []
    for run in RUNS:
        with (root / str(run) / "log").open() as log:
            lines = [line.strip() for line in log if "[flatmc MAIN]" in line]
        calls = [row for row in rows if row["run"] == run]
        if len(lines) != 3 * len(calls):
            raise ValueError("unexpected trace size")
        for i, row in enumerate(calls):
            key = tuple(row[k] for k in ("run", "stream", "hits", "condition"))
            depth = 6 if row["condition"] else 1
            if choice(replay[key]) != row["returned"] or choice(retained[key]) != row["returned"]:
                raise ValueError("replay decision drift")
            scores = []
            for line, prefix in zip(lines[3*i:3*i+2], ("Rumbling Baloth", "Look at the top six cards")):
                match = re.fullmatch(r"\[flatmc MAIN\] " + prefix + r".*: n=(\d+) mean=(-?\d+) values=(\[.*\])", line)
                if not match:
                    raise ValueError("unexpected candidate")
                values = json.loads(match[3])
                if len(values) != depth or int(match[1]) != depth or int(sum(values) / depth) != int(match[2]):
                    raise ValueError("score count or mean drift")
                scores.append(values)
            reason = ("kept-heuristic", "override")[row["returned"]]
            if not lines[3*i+2].startswith(f"[flatmc MAIN] => {reason} "):
                raise ValueError("trace outcome drift")
            result.append(dict(seed=row["seed"], condition=row["condition"], scores=scores))
    return result


def review(records, rows, retained):
    draws, paths = {}, {6: Counter(), 10: Counter()}
    for record, row in zip(records, rows, strict=True):
        key = tuple(row[k] for k in ("run", "stream", "hits", "condition"))
        seed, condition = row["seed"], row["condition"]
        if (record["seed"], record["condition"]) != (seed, condition):
            raise ValueError("wrong stream or depth")
        a, b = record["scores"]
        if any(len(v) != (6 if condition else 1) or any(type(x) is not int for x in v) for v in (a, b)):
            raise ValueError("invalid samples")
        if draws.setdefault(seed, (a[0], b[0])) != (a[0], b[0]):
            raise ValueError("first pair drift")
        if condition:
            path = stages([y - x for x, y in zip(a, b)])
            if (path[0], path[-1]) != tuple(choice(retained[key[:3] + (c,)]) for c in (0, 1)):
                raise ValueError("rule disagrees with picker")
            paths[row["hits"]]["".join("1" if v else "0" for v in path)] += 1
    return paths


if __name__ == "__main__":
    rows = list(read(BASE / "depth.jsonl.gz"))
    retained = checked(rows, RUNS)
    if len(sys.argv) == 2:
        records = extract(Path(sys.argv[1]), retained)
        review(records, rows, retained)
        for record in records:
            print(json.dumps(record))
    else:
        print(json.dumps(review(read(BASE / "scores.jsonl"), rows, retained), indent=2, sort_keys=True))
