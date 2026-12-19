"""Review returned search decisions and separately count capped diagnostics in development logs."""
import argparse
from collections import Counter
import hashlib
import json
from pathlib import Path

from report import parent_attempts
from run_slot import verified_result
from schedule import build_schedule, digest, load_json

COUNTERS = ("started", "returned", "rollouts", "decidedByRollouts")
FAILURE_PREFIX = b"Flat Monte Carlo rollout failed, using the heuristic choice instead: "


def printed_failures(path):
    # Logs are optional and not bound by the attempt's childSha256.
    try:
        with path.open("rb") as stream:
            return sum(line.startswith(FAILURE_PREFIX) for line in stream)
    except FileNotFoundError:
        return None


def completed_search(work, slot, config, attempt):
    path = work / "child.jsonl"
    actual = verified_result(path, attempt["planDigest"], slot, config["propertiesDigest"], config["deckFiles"])
    if actual != attempt["result"]:
        raise ValueError(f"outcome differs for {slot['id']}")
    raw = path.read_bytes()
    if hashlib.sha256(raw).hexdigest() != attempt["childSha256"]:
        raise ValueError(f"changed child evidence for {slot['id']}")
    activity = json.loads(raw.splitlines()[-1])["activity"]
    return [{"seat": row["seat"], "search": {k: row["search"][k] for k in (*COUNTERS, "returnedReasons")}}
            for row in activity if slot["policies"][row["seat"] - 1] == "M"]


def summarize(plan, runs):
    schedule = build_schedule(plan)
    base = runs / schedule["planDigest"]
    config = load_json(base / "config.json")
    if digest(config) != plan["executionConfigDigest"]:
        raise ValueError("frozen configuration differs from plan")
    attempts = parent_attempts(schedule, runs)
    rows = []
    for slot in schedule["slots"]:
        key = slot["id"]
        work = base / key
        attempt = attempts.get(key)
        status = attempt["result"]["status"] if attempt else "MISSING_RECEIPT"
        rows.append({"id": key, "arm": slot["arm"], "status": status,
                     "searchSeats": completed_search(work, slot, config, attempt) if status == "NORMAL" else None,
                     "unverifiedFailureLines": printed_failures(work / "child.log") if attempt else None})

    arms = {}
    for arm in ("control", "candidate"):
        games = [row for row in rows if row["arm"] == arm]
        reasons = Counter()
        totals = Counter()
        for game in games:
            for seat in game["searchSeats"] or []:
                search = seat["search"]
                reasons.update(search["returnedReasons"])
                for key in COUNTERS:
                    totals[key] += search[key]
        arms[arm] = {"statuses": dict(Counter(g["status"] for g in games)),
                     "completedWithSearchPolicy": sum(bool(g["searchSeats"]) for g in games),
                     "searchTotals": dict(totals) or None,
                     "returnedReasons": dict(reasons) if totals else None,
                     "logsObserved": sum(g["unverifiedFailureLines"] is not None for g in games),
                     "gamesWithPrintedFailures": sum(bool(g["unverifiedFailureLines"]) for g in games)}
    return {"version": "COMMANDER_SEARCH_REPORT_V1", "planDigest": schedule["planDigest"],
            "partition": plan["partition"], "condition": plan["condition"],
            "logCaveat": "Unverified messages capped at five per JVM. Neither messages nor returned reasons count all exceptions.",
            "arms": arms, "games": rows}


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("plan", type=Path)
    parser.add_argument("runs", type=Path)
    args = parser.parse_args()
    try:
        print(json.dumps(summarize(load_json(args.plan), args.runs), indent=2, allow_nan=False))
    except (KeyError, TypeError, ValueError, OSError, OverflowError) as error:
        parser.exit(2, f"{error}\n")
