"""Score parent-verified Commander attempt dispositions against the original plan."""
import argparse
from collections import Counter
import json
import math
from pathlib import Path

from schedule import build_schedule, load_json


FAILURES = {"EVALUATION_ABANDONED", "TIMEOUT", "CHILD_FAILURE", "SUPERVISOR_FAILURE",
            "INVALID_EVIDENCE", "UNSTARTED"}


def valid_seat(value):
    return type(value) is int and 1 <= value <= 4


def classify(receipt, focal_seat):
    status = receipt["status"]
    winner = receipt["winnerSeat"]
    outcome = receipt["outcome"]
    start = receipt["startingSeat"]
    if start is not None and not valid_seat(start):
        raise ValueError("invalid starting seat")
    if status == "NORMAL":
        if outcome == "DRAW" and winner is None:
            return "draw"
        if outcome == "WIN" and valid_seat(winner):
            return "win" if winner == focal_seat else "loss"
    elif isinstance(status, str) and status in FAILURES and winner is None and outcome is None:
        if status != "UNSTARTED" or start is None:
            return "unknown"
    raise ValueError("disposition and outcome disagree")


def analyze(plan, results, alpha):
    if type(alpha) not in (int, float) or not 0 < alpha < 1:
        raise ValueError("alpha must be between zero and one")
    schedule = build_schedule(plan)
    if (not isinstance(results, dict) or results.keys() != {"version", "planDigest", "attempts"}
            or results["version"] != "COMMANDER_DISPOSITIONS_V1"
            or results["planDigest"] != schedule["planDigest"] or not isinstance(results["attempts"], list)):
        raise ValueError("expected V1 dispositions for the exact schedule")
    slots = {slot["id"]: slot for slot in schedule["slots"]}
    receipts = {}
    required = {"id", "status", "outcome", "winnerSeat", "startingSeat"}
    for row in results["attempts"]:
        if not isinstance(row, dict) or row.keys() != required or not isinstance(row["id"], str):
            raise ValueError("invalid disposition row")
        key = row["id"]
        if key not in slots or key in receipts:
            raise ValueError(f"unknown or duplicate scheduled slot: {key}")
        receipts[key] = row
    arms = {}
    starts = {}
    for arm in ("control", "candidate"):
        counts = Counter()
        statuses = Counter()
        first_decks = Counter()
        for key, slot in slots.items():
            if slot["arm"] != arm:
                continue
            row = receipts.get(key)
            score = classify(row, slot["focalSeat"]) if row else "unknown"
            counts[score] += 1
            statuses[row["status"] if row else "MISSING_RECEIPT"] += 1
            seat = row["startingSeat"] if row else None
            starts[key] = seat
            if seat is not None:
                first_decks[f"{seat}/{slot['seats'][seat - 1]}"] += 1
        n = counts.total()
        completed = n - counts["unknown"]
        arms[arm] = {"assigned": n, "verifiedGames": completed, "wins": counts["win"],
                     "losses": counts["loss"], "draws": counts["draw"], "unknown": counts["unknown"],
                     "completionRate": completed / n,
                     "conditionalWinRate": counts["win"] / completed if completed else None,
                     "statuses": dict(statuses), "startsBySeatAndDeck": dict(first_decks),
                     "unknownStarts": n - first_decks.total()}
    h, m = arms["control"], arms["candidate"]
    # All blocks are the same size by construction, so these are the block-weighted means.
    n = m["assigned"]
    lower = (m["wins"] - h["wins"] - h["unknown"]) / n
    upper = (m["wins"] + m["unknown"] - h["wins"]) / n
    blocks = len(plan["blocks"])
    radius = math.sqrt(2 * (math.log(2) - math.log(alpha)) / blocks)
    paired_starts = Counter()
    for slot in slots.values():
        if slot["arm"] == "control":
            prefix = f"{slot['block']}/{slot['rotation']}"
            a, b = starts[prefix + "/control"], starts[prefix + "/candidate"]
            comparison = "unknown" if a is None or b is None else "agree" if a == b else "disagree"
            paired_starts[comparison] += 1
    return {"version": "COMMANDER_ANALYSIS_V1", "planDigest": schedule["planDigest"],
            "partition": plan["partition"], "condition": plan["condition"], "blocks": blocks,
            "arms": arms, "pairedStarts": dict(paired_starts), "assignedWinDifference": [lower, upper],
            "alpha": alpha, "independentBlockInterval": [max(-1, lower - radius), min(1, upper + radius)]}


def parent_attempts(schedule, runs):
    """Load each immutable parent record under its original assignment."""
    plan_digest = schedule["planDigest"]
    base = runs / plan_digest
    if not base.is_dir():
        raise ValueError("no attempt directory for this plan")
    attempts = {}
    seats = {slot["id"]: slot["focalSeat"] for slot in schedule["slots"]}
    for path in sorted(base.glob("*/*/*/attempt.json")):
        receipt = load_json(path)
        if (receipt["version"] != "COMMANDER_ATTEMPT_V1" or receipt["planDigest"] != plan_digest
                or receipt["result"]["id"] != path.parent.relative_to(base).as_posix()):
            raise ValueError(f"foreign attempt record: {path}")
        key = receipt["result"]["id"]
        if key not in seats or key in attempts:
            raise ValueError(f"unknown or duplicate scheduled slot: {key}")
        classify(receipt["result"], seats[key])
        attempts[key] = receipt
    return attempts


def collect_attempts(plan, runs):
    schedule = build_schedule(plan)
    attempts = parent_attempts(schedule, runs)
    return {"version": "COMMANDER_DISPOSITIONS_V1", "planDigest": schedule["planDigest"],
            "attempts": [row["result"] for row in attempts.values()]}


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("plan", type=Path)
    parser.add_argument("dispositions", type=Path)
    parser.add_argument("--alpha", type=float, required=True)
    args = parser.parse_args()
    try:
        plan = load_json(args.plan)
        results = collect_attempts(plan, args.dispositions) if args.dispositions.is_dir() else load_json(args.dispositions)
        print(json.dumps(analyze(plan, results, args.alpha), indent=2))
    except (KeyError, TypeError, OSError, ValueError) as error:
        parser.exit(2, f"{error}\n")


if __name__ == "__main__":
    main()
