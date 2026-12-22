"""Compare observed Monte Carlo decisions before and from a global turn."""
import argparse
from collections import Counter, defaultdict
import json
from pathlib import Path

import progress_report
from schedule import build_schedule, load_json


def counts(calls, staged):
    attempts = [c for c in calls if c["firstNanos"] is not None]
    stops = [c for c in calls if c["gate"] == "TIME"]
    return {
        "returned": len(calls),
        "decidedByRollouts": sum(c["decided"] for c in calls),
        "rollouts": sum(c["rollouts"] for c in calls),
        "reasons": dict(Counter(c["reason"] for c in calls)),
        "gates": dict(Counter(c["gate"] for c in calls)),
        "timeStopsPastLimit": sum(c["remainingNanos"] < 0 for c in stops),
        "firstStatuses": dict(Counter(c["firstStatus"] for c in attempts)),
        "firstNanos": sum(c["firstNanos"] for c in attempts),
        "copyNanos": sum(c["stages"]["nanos"]["COPY"] for c in attempts) if staged else None,
        "followUpNanos": sum(c["stages"]["nanos"]["FOLLOW_UP"] for c in attempts) if staged else None,
    }


def window(calls, staged):
    modes = defaultdict(list)
    for call in calls:
        modes[call["mode"]].append(call)
    return {"total": counts(calls, staged),
            "byMode": {mode: counts(group, staged) for mode, group in modes.items()}}


def compare(slot, game, turn):
    """Use the decision turn assigned by progress_report, which accounts for the following flush."""
    if game["id"] != slot["id"]:
        raise ValueError("progress report and schedule disagree on slot")
    seat = slot["focalSeat"]
    progress = game["progress"]
    row = {"id": slot["id"], "status": game["status"], "focalSeat": seat,
           "policy": slot["policies"][seat - 1],
           "progressSha256": progress["progressSha256"] if progress else None,
           "turnsObserved": progress["turnsObserved"] if progress else None,
           "before": None, "fromTurn": None}
    if row["policy"] != "M":
        row["coverage"] = "HEURISTIC"
    elif not progress or "pickerTiming" not in progress:
        row["coverage"] = "NO_TIMING"
    else:
        timing = progress["pickerTiming"]
        staged = "stagesByStatus" in timing
        calls = timing["calls"]
        if any(c["seat"] != seat for c in calls):
            raise ValueError("picker outside focal seat")
        row["before"] = window([c for c in calls if c["turn"] < turn], staged)
        # A turn opening flushes the preceding interval, even on a truncated stream.
        last_covered = progress["turnsObserved"] - (progress["lastSnapshot"]["kind"] == "TURN_BEGAN")
        if last_covered >= turn:
            row["fromTurn"] = window([c for c in calls if c["turn"] >= turn], staged)
        if not progress["finalSearchVerified"]:
            row["coverage"] = "PARTIAL"
        elif row["fromTurn"] is None:
            row["coverage"] = "ENDED_BEFORE_TURN"
        else:
            row["coverage"] = "COMPLETE"
    return row


def summarize(plan, runs, turn):
    if type(turn) is not int or turn < 1:
        raise ValueError("expected a positive global turn")
    schedule = build_schedule(plan)
    observed = progress_report.summarize(plan, runs)
    games = [compare(slot, game, turn)
             for slot, game in zip(schedule["slots"], observed["games"], strict=True)]
    return {"version": "COMMANDER_SEARCH_WINDOWS_V1", "planDigest": schedule["planDigest"],
            "fromTurn": turn, "games": games}


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("plan", type=Path)
    parser.add_argument("runs", type=Path)
    parser.add_argument("--from-turn", type=int, required=True)
    args = parser.parse_args()
    try:
        print(json.dumps(summarize(load_json(args.plan), args.runs, args.from_turn), indent=2, allow_nan=False))
    except (OSError, KeyError, ValueError, TypeError, AttributeError, OverflowError) as error:
        parser.exit(2, f"Search comparison stopped: {error}\n")
