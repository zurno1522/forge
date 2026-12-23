"""Review optional combat prediction measurements from a single local child log."""
import argparse
from collections import Counter, defaultdict
import hashlib
import json
from pathlib import Path
from typing import NamedTuple

from resource_report import distribution

PREFIX = b"COMBAT_WORKER_V1 "
SLOW_NANOS = 100_000_000


class Worker(NamedTuple):
    game: str
    turn: int
    wait: str
    outcome: str
    duration: int
    calls: int
    empty: int
    aborted: int
    elapsed: int


def parse(line):
    fields = line.rstrip(b"\r\n").decode("ascii").split()
    if len(fields) != 10 or fields[0] != "COMBAT_WORKER_V1":
        raise ValueError("malformed combat timing")
    _, game, turn, wait, outcome, duration, calls, empty, aborted, elapsed = fields
    if (game not in ("MAIN", "COPY") or wait not in ("RETURNED", "TIMED_OUT", "ERROR", "INTERRUPTED")
            or outcome not in ("RETURNED", "EXPIRED", "THREW", "UNOBSERVED")):
        raise ValueError("unknown combat worker classification")
    numbers = (turn, duration, calls, empty, aborted, elapsed)
    if not all(x.isdecimal() and len(x) <= 19 and int(x) < 2**63 for x in numbers):
        raise ValueError("invalid combat timing counter")
    turn, duration, calls, empty, aborted, elapsed = map(int, numbers)
    if (empty + aborted > calls or elapsed > duration or (not calls and elapsed)
            or (outcome == "UNOBSERVED" and (duration or calls))
            or (wait == "RETURNED" and outcome not in ("RETURNED", "EXPIRED"))):
        raise ValueError("inconsistent combat timing")
    return Worker(game, turn, wait, outcome, duration, calls, empty, aborted, elapsed)


def group(rows):
    return {
        "workers": len(rows),
        "withPrediction": sum(bool(r.calls) for r in rows),
        "waits": dict(Counter(r.wait for r in rows)),
        "outcomes": dict(Counter(r.outcome for r in rows)),
        "workerNanos": sum(r.duration for r in rows),
        "predictionCalls": sum(r.calls for r in rows),
        "noAttackers": sum(r.empty for r in rows),
        "aborted": sum(r.aborted for r in rows),
        "predictionNanos": sum(r.elapsed for r in rows),
        "longestPredictionTotal": max((r for r in rows if r.calls), key=lambda r: r.elapsed)._asdict()
        if any(r.calls for r in rows) else None,
        "perWorkerPredictionNanos": distribution(r.elapsed for r in rows if r.calls),
    }


def summarize(path):
    groups = defaultdict(list)
    checksum = hashlib.sha256()
    partial = False
    with path.open("rb") as stream:
        for line in stream:
            checksum.update(line)
            if not line.endswith(b"\n"):
                partial = True
                continue
            if not line.startswith(PREFIX):
                continue
            row = parse(line)
            category = "interrupted" if row.wait != "RETURNED" or row.outcome != "RETURNED" else (
                "slow" if row.duration >= SLOW_NANOS else "ordinary")
            groups[(row.game, category)].append(row)
    return {"logSha256": checksum.hexdigest(), "partialTail": partial, "slowNanos": SLOW_NANOS,
            "observed": sum(map(len, groups.values())),
            "groups": {f"{game}/{kind}": group(rows) for (game, kind), rows in sorted(groups.items())}}


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("log", type=Path)
    args = parser.parse_args()
    try:
        print(json.dumps(summarize(args.log), indent=2, allow_nan=False))
    except (OSError, ValueError) as error:
        parser.exit(2, f"Combat timing review stopped: {error}\n")
