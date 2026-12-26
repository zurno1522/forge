"""Audit existing progress files against reviewed receipts. Run from the Forge root."""
from pathlib import Path
import sys

from linkage import anchors

sys.path.insert(0, "tools/commander-benchmark")
from progress_report import summarize
from schedule import digest, load_json


def inspect(directories):
    base = Path(__file__).resolve().parent.parent
    sources = {row["planDigest"]: row for name in ("operation-timing", "minimum-admission")
               for row in load_json(base / (name + ".json"))["runs"]}
    for path in directories:
        plan = load_json(path)
        source = sources.pop(digest(plan))
        game, = [g for g in summarize(plan, path.parent / "runs")["games"] if g["status"] != "MISSING_RECEIPT"]
        p = game["progress"]
        if (game["id"] != source["result"]["id"] or game["status"] != "NORMAL"
                or not p["finalSearchVerified"] or p["progressSha256"] != source["progressSha256"]):
            raise ValueError("unverified progress")
        timing = p["pickerTiming"]
        if any(timing["operations"][k] for k in ("interruptedCalls", "truncatedCalls", "excludedAttempts")):
            raise ValueError("incomplete operation evidence")
        calls = timing["calls"]
        attempts = [a for c in calls for a in c["evidence"]["attempts"]]
        lookup = anchors(calls)
        if len(lookup) != 2 * len(set(lookup.values())):
            raise ValueError("nonunique identities")
        print(source["policy"], game["id"], len(calls), len(attempts), len(lookup) // 2,
              sum(check["workerTimeouts"] for a in attempts for check in a["work"]["checks"]))
    if sources:
        raise ValueError("missing reviewed games")


if __name__ == "__main__":
    inspect(map(Path, sys.argv[1:]))
