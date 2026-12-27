"""ST73j. Lower bounds for a full original-game capture using verified V11 counters."""
import hashlib
import json
from pathlib import Path
import sys

from outside import HERE, load_json, summarize

FIXTURE_LIMIT = 8192


def minimum(rows):
    """Caller verifies progress first. Use counter deltas at consecutive openings."""
    if len(rows) < 2 or rows[-1]["kind"] != "MATCH_END":
        raise ValueError("missing closed game")
    previous = [0] * 4
    counts = []
    for i, row in enumerate(rows):
        if i < len(rows) - 1 and (row["kind"] != "TURN_BEGAN" or row["turn"] != i + 1):
            raise ValueError("missing turn opening")
        activity = sorted(row["activity"], key=lambda a: a["seat"])
        if [a["seat"] for a in activity] != [1, 2, 3, 4]:
            raise ValueError("missing or duplicate seat")
        current = [a["priorityCalls"] for a in activity]
        if any(type(c) is not int or c < p for c, p in zip(current, previous)):
            raise ValueError("invalid seat counter")
        if i:
            counts.append(sum(current) - sum(previous))
        elif any(current):
            raise ValueError("priority before first turn")
        previous = current
    # One open, at least one observed phase, one close. Each main-loop
    # priority invocation also has its own preceding state check.
    edges = [3 + 4 * n for n in counts]
    total = 0
    overflow = None
    for turn, n in enumerate(edges, 1):
        total += n
        if total > FIXTURE_LIMIT and overflow is None:
            overflow = turn
    return dict(turns=len(counts), calls=sum(counts), minimumEdges=total,
                largestTurnMinimum=max(edges), overFixtureLimitByTurn=overflow)


def audit(root, source):
    plan = load_json(root / "plan.json")
    report = summarize(plan, root / "runs")
    slot = source["slot"]
    game, = (g for g in report["games"] if g["id"] == slot)
    if report["planDigest"] != source["planDigest"] or game["status"] != "NORMAL":
        raise ValueError("foreign plan or incomplete result")
    progress = game["progress"]
    folder = root / "runs" / report["planDigest"] / slot
    receipt = load_json(folder / "attempt.json")
    data = (folder / "progress.jsonl").read_bytes()
    if (receipt["result"] != source["result"] or receipt["childSha256"] != source["childSha256"]
            or not progress["finalSearchVerified"] or progress["partialTailBytes"]
            or progress["progressSha256"] != source["progressSha256"]
            or hashlib.sha256(data).hexdigest() != source["progressSha256"]
            or progress["turnsObserved"] != source["turns"]
            or progress["lastSnapshot"]["elapsedNanos"] != source["matchNanos"]):
        raise ValueError("source differs from retained game")
    rows = [json.loads(line) for line in data.splitlines()]
    if any(row["version"] != "COMMANDER_PROGRESS_V11" or row["clockPolicy"] != "operations"
           for row in rows):
        raise ValueError("expected V11 operations")
    return dict(slot=slot, planDigest=report["planDigest"], **minimum(rows))


if __name__ == "__main__":
    sources = load_json(HERE.parents[1] / "F4-E4-T5/advance-profile/live-results.json")
    print(json.dumps([audit(Path(root), source) for root, source in
                      zip(sys.argv[1:], sources, strict=True)], indent=2))
