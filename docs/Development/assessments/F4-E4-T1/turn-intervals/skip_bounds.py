"""Bound elapsed time by reason without inferring the missing order of priority skips."""
from collections import Counter, defaultdict
from hashlib import sha256
import json
from pathlib import Path
import sys

from priority_cost import load_json, verified_calls


def bounds(calls, counts):
    windows = defaultdict(list)
    for call in calls:
        windows[call["turn"], call["seat"]].append(call["nanos"])
    result = defaultdict(Counter)
    mixed = 0
    for key, reasons in counts.items():
        times = sorted(windows.pop(key, ()))
        if (any(type(n) is not int or n <= 0 for n in reasons.values())
                or sum(reasons.values()) != len(times)):
            raise ValueError("skip count differs from seat and turn calls")
        if len(reasons) > 1:
            mixed += sum(times)
        for reason, n in reasons.items():
            result[reason].update(calls=n, minimumNanos=sum(times[:n]), maximumNanos=sum(times[-n:]))
    if windows:
        raise ValueError("calls without a seat and turn counter")
    return dict(totalNanos=sum(c["nanos"] for c in calls), mixedNanos=mixed,
                reasons=dict(sorted(result.items())))


def review(root, prior):
    captured = prior["capture"]
    folder, turns, calls = verified_calls(root, prior)
    data = (folder / "progress.jsonl").read_bytes()
    if sha256(data).hexdigest() != captured["progressSha256"]:
        raise ValueError("progress differs from archived capture")
    rows = [json.loads(line) for line in data.splitlines()]
    counts = {(turn["turn"], a["seat"]): a["availability"]["prioritySkips"]
              for turn, end in zip(turns, rows[1:], strict=True)
              if turn["noPicker"] for a in end["activity"]}
    return dict(slot=captured["result"]["id"], **bounds(calls, counts))


if __name__ == "__main__":
    print(json.dumps(review(Path(sys.argv[1]), load_json(Path(sys.argv[2]))), indent=2))
