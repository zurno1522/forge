"""Audit nominal Commander clocks, priority entries and observed turn overruns offline."""
import argparse
from collections import Counter, defaultdict
import json
from pathlib import Path
from statistics import median

import progress_report
from rotation_report import deck_labels
from schedule import build_schedule, digest, load_json, unique_fields


def turn_costs(games, turn_ms):
    """Only count time through the second-candidate check. Missing checks contribute zero."""
    allowance = turn_ms * 1_000_000
    intervals = defaultdict(list)
    routes = Counter()
    for key, calls in games.items():
        for call in calls:
            routes[call["mode"]] += 1
            intervals[key, call["seat"], call["turn"]].append(call)
    exceeded = set()
    maximum = None
    clipped = 0
    admitted = past = projected = 0
    for identity, calls in intervals.items():
        observed = capped = 0
        for call in calls:
            check = call["checkNanos"]
            if check is None:
                continue
            observed += check
            capped += check if call["limitNanos"] is None else min(check, call["limitNanos"])
            maximum = max(maximum or 0, observed)
            # Ignore all time after previous checks, giving the current call
            # the most favorable possible balance. Keep the native estimate.
            if call["gate"] == "ALLOWED":
                admitted += 1
                if observed > allowance:
                    past += 1
                elif observed + call["firstNanos"] > allowance:
                    projected += 1
        if observed > allowance:
            exceeded.add(identity)
            if capped > allowance:
                clipped += 1
    return {"games": len(games), "callsByMode": dict(routes), "turnsWithReturns": len(intervals),
            "turnsOverBudget": len(exceeded), "gamesOverBudget": len({k[0] for k in exceeded}),
            "turnsStillOverAfterClipping": clipped,
            "maxObservedSubtotalNanos": maximum,
            "admittedChallengers": {"total": admitted, "alreadyPastTurnAllowance": past,
                                   "projectionExceedsTurnAllowance": projected,
                                   "undetermined": admitted - past - projected}}


def compare(plan, report, turn_ms):
    schedule = build_schedule(plan)
    if plan["condition"] != "H/M":
        raise ValueError("expected H/M schedule")
    if (report["planDigest"] != schedule["planDigest"] or type(turn_ms) is not int
            or not 0 <= turn_ms <= 60000):
        raise ValueError("expected matching plan and configured turn budget")
    controls = defaultdict(list)
    timed = {}
    statuses = {"control": Counter(), "candidate": Counter()}
    excluded = {}
    for slot, game in zip(schedule["slots"], report["games"], strict=True):
        key, arm = slot["id"], slot["arm"]
        if game["id"] != key:
            raise ValueError("progress and schedule disagree")
        statuses[arm][game["status"]] += 1
        p = game["progress"]
        if game["status"] != "NORMAL" or not p or not p["finalSearchVerified"]:
            excluded[key] = game["status"] if game["status"] != "NORMAL" else "UNVERIFIED_PROGRESS"
            continue
        if arm == "control":
            by_seat = {r["seat"]: r["priorityCalls"] for r in p["lastSnapshot"]["activity"]}
            controls[slot["block"]].append({deck: by_seat[i] for i, deck in enumerate(slot["seats"], 1)})
        elif "M" in slot["policies"]:
            if "pickerTiming" not in p:
                excluded[key] = "NO_TIMING"
                continue
            calls = p["pickerTiming"]["calls"]
            if any(c["seat"] != slot["focalSeat"] for c in calls):
                raise ValueError("unexpected search outside the focal seat")
            timed[key] = calls

    complete = {block for block, rows in controls.items() if len(rows) == 4}
    for slot in schedule["slots"]:
        if slot["arm"] == "control" and slot["block"] not in complete:
            excluded.setdefault(slot["id"], "INCOMPLETE_CONTROL_ROTATION")
    priority = {}
    rows = [row for block in sorted(complete) for row in controls[block]]
    focal = plan["decks"][0]
    for deck in plan["decks"]:
        entries = [row[deck] for row in rows]
        priority[deck] = {"total": sum(entries), "median": median(entries) if entries else None,
                          "gamesAboveFocal": sum(row[deck] > row[focal] for row in rows)}
    return {"version": "COMMANDER_BUDGET_REVIEW_V1", "planDigest": report["planDigest"],
            "statuses": statuses, "excluded": excluded, "completeControlBlocks": sorted(complete),
            "controlGames": 4 * len(complete), "priorityCallsByDeck": priority,
            "turnBudgetMs": turn_ms, "focalDeck": plan["decks"][0],
            "monteCarlo": turn_costs(timed, turn_ms)}


def summarize(plan, runs):
    report = progress_report.summarize(plan, runs)
    base = runs / report["planDigest"]
    # The verified child registration checks the same properties digest for every seat.
    config = load_json(base / "config.json")
    if digest(config) != plan["executionConfigDigest"]:
        raise ValueError("frozen configuration differs from plan")
    for game in report["games"]:
        if game["status"] == "NORMAL" and game["progress"] and game["progress"]["finalSearchVerified"]:
            with (base / game["id"] / "child.jsonl").open("rb") as f:
                registration = json.loads(f.readline(), object_pairs_hook=unique_fields)
            properties = registration["participants"][0]["properties"]
            if digest(properties) != config["propertiesDigest"]:
                raise ValueError("unexpected profile")
            result = compare(plan, report, int(properties["FLAT_MC_TURN_BUDGET_MS"]))
            result["decisionBudgetMs"] = int(properties["FLAT_MC_DECISION_BUDGET_MS"])
            result["decks"] = deck_labels(plan, registration)
            return result
    raise ValueError("no verified final progress for a profile check")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("plan", type=Path)
    parser.add_argument("runs", type=Path)
    args = parser.parse_args()
    try:
        print(json.dumps(summarize(load_json(args.plan), args.runs), indent=2, allow_nan=False))
    except (OSError, KeyError, ValueError, TypeError, AttributeError, OverflowError) as error:
        parser.exit(2, f"Budget review stopped: {error}\n")
