"""Review matched completion and effective game deadlines from parent receipts."""
import argparse
from collections import Counter
import json
from pathlib import Path

from report import parent_attempts
from resource_report import measurement, seconds
from schedule import build_schedule, digest, load_json

# Parent times are differences of floating-point monotonic readings.
EPSILON = 1e-6


def describe(receipt, wall, game):
    status = receipt["result"]["status"] if receipt else "MISSING_RECEIPT"
    row = {"status": status, "releaseSeconds": None, "gameWindowSeconds": None,
           "deadlineObserved": None}
    process = receipt.get("process") if receipt else None
    if process is None:
        if status not in ("MISSING_RECEIPT", "UNSTARTED", "SUPERVISOR_FAILURE"):
            raise ValueError(f"missing process evidence for {status}")
        return row

    evidence = measurement(process, status)
    release = evidence["startup"]
    row["releaseSeconds"] = release
    if release is not None:
        if release >= wall:
            raise ValueError("game released at or after wall deadline")
        row["gameWindowSeconds"] = min(game, wall - release)

    # The supervisor uses the earlier deadline. Retain its clock on a tie
    # because subtraction here can round slightly differently from launch.
    clock = evidence["timeoutClock"]
    if clock:
        due = wall
        if clock == "game":
            due = release + game
            if due > wall + EPSILON:
                raise ValueError("game deadline follows wall deadline")
            row["deadlineObserved"] = "GAME"
        elif release is None:
            row["deadlineObserved"] = "WALL_BEFORE_RELEASE"
        else:
            if release + game < wall - EPSILON:
                raise ValueError("wall deadline follows game deadline")
            row["deadlineObserved"] = "WALL_AFTER_RELEASE"
        if evidence["wall"] - (evidence["cleanup"] or 0) < due - EPSILON:
            raise ValueError("deadline reported before expiration")
    return row


def summarize(plan, runs):
    schedule = build_schedule(plan)
    config = load_json(runs / schedule["planDigest"] / "config.json")
    if digest(config) != plan["executionConfigDigest"]:
        raise ValueError("frozen configuration differs from plan")
    wall, game = seconds(config["wallSeconds"]), seconds(config["gameSeconds"])
    if not wall or not game:
        raise ValueError("deadlines must be positive")

    attempts = parent_attempts(schedule, runs)
    pairs = {}
    for slot in schedule["slots"]:
        key = slot["block"], slot["rotation"]
        pair = pairs.setdefault(key, {"block": slot["block"], "rotation": slot["rotation"],
                                      "focalSeat": slot["focalSeat"]})
        pair[slot["arm"]] = describe(attempts.get(slot["id"]), wall, game)

    completion = Counter((p["control"]["status"] == "NORMAL", p["candidate"]["status"] == "NORMAL")
                         for p in pairs.values())
    arms = {}
    for arm in ("control", "candidate"):
        rows = [pair[arm] for pair in pairs.values()]
        arms[arm] = {
            "statuses": dict(Counter(r["status"] for r in rows)),
            "observedReleases": sum(r["releaseSeconds"] is not None for r in rows),
            "shortenedWindows": sum(r["gameWindowSeconds"] is not None and r["gameWindowSeconds"] < game - EPSILON
                                    for r in rows),
            "timeoutsByDeadline": dict(Counter(r["deadlineObserved"] for r in rows if r["status"] == "TIMEOUT")),
        }
    return {"version": "COMMANDER_DEADLINE_REPORT_V1", "planDigest": schedule["planDigest"],
            "partition": plan["partition"], "condition": plan["condition"],
            "wallSeconds": wall, "gameSeconds": game, "arms": arms,
            "completion": {"assignedPairs": len(pairs), "both": completion[True, True],
                           "controlOnly": completion[True, False], "candidateOnly": completion[False, True],
                           "neither": completion[False, False]},
            "pairs": list(pairs.values())}


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("plan", type=Path)
    parser.add_argument("runs", type=Path)
    args = parser.parse_args()
    try:
        print(json.dumps(summarize(load_json(args.plan), args.runs), indent=2, allow_nan=False))
    except (KeyError, TypeError, ValueError, OSError, OverflowError) as error:
        parser.exit(2, f"{error}\n")
