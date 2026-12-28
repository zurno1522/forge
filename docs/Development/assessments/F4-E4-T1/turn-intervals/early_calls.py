"""ST73p. Explain the earliest divergence without matching calls across a changed path."""
from hashlib import sha256
from itertools import zip_longest
import json
from pathlib import Path
import sys

from outside import load_json, summarize


def first_difference(a, b, key):
    # Activity drains at the next snapshot. The final row's turn field is zero.
    for i, (left, right) in enumerate(zip_longest(a, b)):
        if left is None or right is None:
            return i
        def field(row):
            return {item["seat"]: item[key] for item in row["activity"]}
        if field(left) != field(right):
            return i
    return None


def read(root, expected):
    report = summarize(load_json(root / "plan.json"), root / "runs")
    key = expected["result"]["id"]
    game, = (g for g in report["games"] if g["id"] == key)
    progress = game["progress"]
    folder = root / "runs" / report["planDigest"] / key
    raw = (folder / "progress.jsonl").read_bytes()
    if (report["planDigest"] != expected["planDigest"] or game["status"] != "NORMAL"
            or not progress["finalSearchVerified"] or progress["partialTailBytes"]
            or progress["progressSha256"] != expected["progressSha256"]
            or sha256(raw).hexdigest() != expected["progressSha256"]):
        raise ValueError("foreign or incomplete progress")
    return [json.loads(line) for line in raw.splitlines()], progress["pickerTiming"]["calls"]


def describe(call):
    return dict(reason=call["reason"], gate=call["gate"], disposition=call["disposition"],
                rollouts=call["rollouts"], firstStageNanos=call["stages"]["nanos"],
                **{k: call[k] for k in ("firstNanos", "checkNanos", "limitNanos",
                                         "projectedNanos", "marginNanos")})


def work(call):
    attempt = call["evidence"]["attempts"][0]
    w = attempt["work"]
    if w["checksTruncated"]:
        raise ValueError("incomplete first rollout")
    return dict(candidate=attempt["candidate"], candidates=call["evidence"]["candidates"],
                status=call["firstStatus"], checks=[m["site"] for m in w["checks"]],
                **{k: w[k] for k in ("loops", "passes", "choices", "submissions")})


def review(root, prior):
    a, stock = read(root / "reference", prior["reference"])
    b, marked = read(root / "capture", prior["capture"])
    turns = {k: first_difference(a, b, k) for k in ("search", "availability", "priorityCalls")}
    calls = []
    # Review the opening calls through the first gate difference. Require
    # matching seat/turn, route, and recorded first-attempt work for this prefix.
    for x, y in zip(stock, marked):
        def key(c):
            return c["turn"], c["seat"], c["mode"], c["disposition"]["route"]
        if key(x) != key(y) or work(x) != work(y):
            raise ValueError("no structurally comparable prefix")
        calls.append(dict(turn=x["turn"], seat=x["seat"], mode=x["mode"], work=work(x),
                          reference=describe(x), capture=describe(y)))
        if x["gate"] != y["gate"]:
            if x["turn"] != turns["search"]:
                raise ValueError("earlier search divergence")
            return dict(slot=prior["reference"]["result"]["id"], firstDifferences=turns, openingCalls=calls)
        if x["disposition"] != y["disposition"]:
            raise ValueError("earlier selection changed")
    raise ValueError("no divergent gate in common prefix")


if __name__ == "__main__":
    print(json.dumps(review(Path(sys.argv[1]), load_json(Path(sys.argv[2]))), indent=2))
