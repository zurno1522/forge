"""Report original game clocks for one preflighted V11 development pair."""
from collections import Counter
from hashlib import sha256
import json
from pathlib import Path
import sys

from outside import outside, load_json, summarize
from verify_operations import bound_turns


def partitions(turns):
    """Keep both partitions disjoint internally. Nested picker and land times overlap priority."""
    activity, phases = Counter(), Counter()
    calls = [0] * 4
    priority = [0] * 4
    for turn in turns:
        activity.update(turn["activity"])
        for phase, elapsed in turn["phases"]:
            phases[phase] += elapsed
        for i in range(4):
            calls[i] += turn["calls"][i]
            priority[i] += turn["priorityNanosBySeat"][i]
    elapsed = sum(turn["elapsedNanos"] for turn in turns)
    if sum(activity.values()) != elapsed or sum(phases.values()) != elapsed or sum(priority) != activity["priority"]:
        raise ValueError("inconsistent original game clocks")
    return dict(turns=len(turns), elapsedNanos=elapsed, callsBySeat=calls,
                activityNanos=dict(activity), phaseNanos=dict(phases), priorityNanosBySeat=priority,
                landWithinPriorityNanos=sum(t["landWithinPriority"] for t in turns),
                pickerWithinPriorityNanos=sum(sum(t["pickerNanosBySeat"]) for t in turns))


def audit(root, key, captured):
    report = summarize(load_json(root / "plan.json"), root / "runs")
    game, = (g for g in report["games"] if g["id"] == key)
    progress = game["progress"]
    if (game["status"] != "NORMAL" or not progress or not progress["finalSearchVerified"]
            or progress["partialTailBytes"] or progress["lastSnapshot"]["version"] != "COMMANDER_PROGRESS_V11"
            or progress["lastSnapshot"]["clockPolicy"] != "operations"):
        raise ValueError("expected closed normal V11 game")
    folder = root / "runs" / report["planDigest"] / key
    receipt = load_json(folder / "attempt.json")
    data = (folder / "progress.jsonl").read_bytes()
    if sha256(data).hexdigest() != progress["progressSha256"]:
        raise ValueError("progress changed")
    rows = [json.loads(line) for line in data.splitlines()]
    process = receipt["process"]
    totals = rows[-1]["activity"]
    reasons = Counter()
    for a in totals:
        reasons.update(a["search"]["returnedReasons"])
    no_picker = [t for first, end in zip(rows, rows[1:]) if (t := outside(first, end)) is not None]
    result = dict(planDigest=report["planDigest"], progressSha256=progress["progressSha256"],
                  childSha256=receipt["childSha256"], result=receipt["result"],
                  nativeMatchNanos=rows[-1]["elapsedNanos"], turns=progress["turnsObserved"],
                  priorityCalls=sum(a["priorityCalls"] for a in totals),
                  launchToReapSeconds=process["launchToReapSeconds"],
                  childCpuSeconds=process["userCpuSeconds"] + process["systemCpuSeconds"],
                  returnedReasons=dict(sorted(reasons.items())),
                  search={k: sum(a["search"][k] for a in totals)
                          for k in ("started", "returned", "rollouts", "decidedByRollouts")},
                  noPickerTurns=len(no_picker), noPickerNanos=sum(t["elapsedNanos"] for t in no_picker))
    if captured:
        source = bound_turns(folder, progress, receipt["childSha256"])
        turns = source["turns"]
        quiet = [t for t in turns if t["noPicker"]]
        result.update(edgesSha256=sha256((folder / "edges.txt").read_bytes()).hexdigest(),
                      boundaries=source["boundaries"], beforeFirstTurnNanos=source["beforeFirstTurnNanos"],
                      allTurns=partitions(turns), noPicker=partitions(quiet),
                      longestNoPicker=max(quiet, key=lambda t: t["elapsedNanos"], default=None))
    return result


def pair(root, key, preflight):
    if key not in ("20/2/candidate", "2/3/candidate"):
        raise ValueError("unplanned development slot")
    result = {}
    for arm in ("reference", "capture"):
        report = audit(root / arm, key, arm == "capture")
        if report["planDigest"] != preflight[arm]["planDigest"]:
            raise ValueError("wrong preflight for diagnostic pair")
        result[arm] = report
    return result


if __name__ == "__main__":
    print(json.dumps(pair(Path(sys.argv[1]), sys.argv[2], load_json(Path(sys.argv[3]))), indent=2))
