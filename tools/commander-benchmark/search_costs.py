"""Compare the first attempt on informed decisions with elapsed and projected time stops."""
import argparse
from collections import Counter, defaultdict
import json
from pathlib import Path

import first_attempt_work
import progress_report
from resource_report import distribution
from schedule import build_schedule, load_json


def category(call):
    if call["gate"] == "TIME":
        return "elapsed" if call["remainingNanos"] < 0 else "projected"
    return "informed" if call["decided"] else "other"


def costs(samples):
    stages = Counter()
    first = []
    for _, call in samples:
        if call["firstNanos"] is not None:
            first.append(call["firstNanos"])
            stages.update(call["stages"]["nanos"])
    return {"games": len({key for key, _ in samples}), "returns": len(samples),
            "firstNanos": sum(first), "firstAttemptNanos": distribution(first),
            "stageNanos": dict(stages)}


def breakdown(samples):
    groups = defaultdict(list)
    for key, call in samples:
        groups[category(call)].append((key, call))
    return {name: costs(rows) for name, rows in sorted(groups.items())}


def group(games, boundary):
    samples = []
    windows = defaultdict(list)
    ranked = []
    for key, calls in games.items():
        stops = [c for c in calls if c["gate"] == "TIME"]
        ranked.append({"id": key, "returns": len(calls), "stops": len(stops),
                       "stoppedFirstNanos": sum(c["firstNanos"] for c in stops)})
        for call in calls:
            samples.append((key, call))
            window = "before" if call["turn"] < boundary else "fromTurn"
            windows[window, call["mode"]].append((key, call))
    limits = Counter(c["limitNanos"] for _, c in samples if c["limitNanos"] is not None)
    common = limits.most_common(1)[0][0] if limits else None
    return {"games": len(games), "returns": len(samples),
            "mostCommonLimitNanos": common,
            "atCommonLimit": breakdown([(k, c) for k, c in samples if common is not None and c["limitNanos"] == common]), "totals": breakdown(samples),
            "byWindowAndMode": {f"{w}/{mode}": breakdown(rows) for (w, mode), rows in sorted(windows.items())},
            "byGame": sorted(ranked, key=lambda r: (-r["stoppedFirstNanos"], r["id"]))}


def compare(schedule, report, boundary, *, follow_ups=False):
    if type(boundary) is not int or boundary < 1 or report["planDigest"] != schedule["planDigest"]:
        raise ValueError("expected positive global turn and matching plan")
    groups = defaultdict(dict)
    unavailable = {}
    for slot, game in zip(schedule["slots"], report["games"], strict=True):
        key, seat = slot["id"], slot["focalSeat"]
        if game["id"] != key:
            raise ValueError("progress and schedule disagree")
        if slot["policies"][seat - 1] != "M":
            continue
        progress = game["progress"]
        timing = progress.get("pickerTiming") if progress else None
        if not timing or "stagesByStatus" not in timing:
            unavailable[key] = game["status"]
            continue
        calls = timing["calls"]
        if any(c["seat"] != seat for c in calls):
            raise ValueError("picker outside focal seat")
        coverage = "verified" if progress["finalSearchVerified"] else "partial"
        groups[slot["arm"], coverage][key] = calls
    summarize_group = first_attempt_work.group if follow_ups else group
    return {"planDigest": schedule["planDigest"], "fromTurn": boundary, "withoutStageTiming": unavailable,
            "groups": {f"{a}/{c}": summarize_group(games, boundary) for (a, c), games in sorted(groups.items())}}


def summarize(plan, runs, boundary, *, follow_ups=False):
    return compare(build_schedule(plan), progress_report.summarize(plan, runs), boundary, follow_ups=follow_ups)


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("plan", type=Path)
    parser.add_argument("runs", type=Path)
    parser.add_argument("--from-turn", type=int, required=True)
    parser.add_argument("--follow-ups", action="store_true",
                        help="measure simulated priority calls admitted during the first attempt")
    args = parser.parse_args()
    try:
        print(json.dumps(summarize(load_json(args.plan), args.runs, args.from_turn,
                                   follow_ups=args.follow_ups), indent=2, allow_nan=False))
    except (OSError, KeyError, ValueError, TypeError, AttributeError, OverflowError) as error:
        parser.exit(2, f"Search cost review stopped: {error}\n")
