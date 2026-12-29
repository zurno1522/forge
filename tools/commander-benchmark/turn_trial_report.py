"""Review isolated Doctor turn or decision budget trials, including timed out prefixes."""
import argparse
from collections import Counter
from copy import deepcopy
import json
from pathlib import Path

from budget_trial_report import common_inputs, outcomes, record_home
from prepare_budget_trial import BASE_AT_FOUR, BUDGET, TURN, TURN_TRIAL, TURN_OPTION, frozen_trial, trial_digest
from progress_report import summarize
from report import parent_attempts
from runtime_inputs import file_hash
from schedule import build_schedule, digest, load_json
from search_report import WAIT_HEADER
from split_review import LINEUP, check_lineup

PAIRS = ("PAIRED", "PRUNED_PAIR")
PLAN = LINEUP.parents[1] / "F4-E4-T1/clash-reliability-plan.json"


def inputs(config, record, level, lineup, decision="750"):
    """Verify each effective profile before normalizing to the reviewed Default for comparison."""
    args = config["javaCommand"]
    if (frozen_trial(args) != (decision, level)
            or [a for a in args if a.startswith("-Xmx")] != ["-Xmx1g"]
            or (config["gameSeconds"], config["wallSeconds"], config["cleanupSeconds"]) != (180, 240, 8)):
        raise ValueError("changed turn trial settings")
    inspected = load_json(record)
    original = deepcopy(inspected)
    for seat in original["participants"]:
        seat["properties"].update({BUDGET: "450", TURN: "2000"})
    profile = trial_digest(original, inspected, lineup["propertiesDigest"], decision, level)
    if profile != config["propertiesDigest"]:
        raise ValueError("wrong inspection profile")
    normalized = dict(config, javaCommand=[a for a in args if a != f"{TURN_OPTION}={level}"],
                      propertiesDigest=lineup["propertiesDigest"])
    decks = check_lineup(normalized, lineup)
    return common_inputs(normalized, record, decision), original, decks


def coverage(calls, availability, decision_ms=750):
    """Skips precede a search. Unscored work, fallback and rejected returns may overlap."""
    result = outcomes(calls)
    skips = availability["prioritySkips"]
    attempts = [a for c in calls for a in c["evidence"]["attempts"]]
    result.update(
        priorityEntries=sum(skips.values()) + sum(c["mode"] != "ATTACK" for c in calls),
        budgetSkips=sum(n for k, n in skips.items() if k.endswith("_BUDGET")),
        pauseSkips=sum(n for k, n in skips.items() if k.endswith("_PAUSED")),
        observedAttempts=len(attempts), unscored=sum(not a["scored"] for a in attempts),
        decided=sum(c["decided"] for c in calls), comparisons=Counter(c["comparison"] for c in calls),
        deeper=sum(c["comparison"] in PAIRS and c["pairedRounds"] >= 2 for c in calls))
    routes, grants = {}, Counter()
    for c in calls:
        when = "later" if c["turnClock"]["remainingNanos"] < c["turnClock"]["turnBudgetNanos"] else "first"
        if c["comparison"] == "FALLBACK":
            # The normal extension is 2x the request. End-step doubles that request first.
            full = decision_ms * 1_000_000 * (4 if c["mode"] == "END_STEP" else 2)
            limit = c["limitNanos"]
            if limit is None:
                grants["noGrant"] += 1
            elif limit == full:
                grants["full"] += 1
            elif limit == c["turnClock"]["remainingNanos"]:
                grants["turnClipped"] += 1
            else:
                grants["otherReduced"] += 1
        route = c["disposition"]["route"]
        group = routes.setdefault(route, dict(first=Counter(), later=Counter()))[when]
        group["calls"] += 1
        group["paired"] += int(c["comparison"] in PAIRS)
    return dict(result, routes=routes, fallbackGrants=grants)


def missed_baselines(calls):
    """Keep the local application boundary, without exporting card names or hidden state."""
    misses = []
    for n, c in enumerate(calls, 1):
        if c["reason"] != "heuristic-unsimulatable":
            continue
        attempts = c["evidence"]["attempts"]
        misses.append(dict(call=n, turn=c["turn"], firstStatus=c["firstStatus"],
                           disposition=c["disposition"], limitNanos=c["limitNanos"],
                           elapsedNanos=c["turnClock"]["elapsedNanos"],
                           scored=[a["scored"] for a in attempts],
                           firstSites=[check["site"] for check in attempts[0]["work"]["checks"]]
                           if attempts else []))
    return misses


def observe(root, plan, schedule, slot, decision_ms=750):
    runs = root / "runs"
    key = slot["id"]
    records = parent_attempts(schedule, runs)
    if set(records) != {key}:
        raise ValueError("expected exactly one assigned game per home")
    row = records[key]
    game, = [g for g in summarize(plan, runs)["games"] if g["id"] == key]
    p = game["progress"]
    if (game["status"] not in ("NORMAL", "TIMEOUT") or not p or not p["lastSnapshot"]
            or p["lastSnapshot"]["clockPolicy"] != "operations"
            or (game["status"] == "NORMAL" and not p["finalSearchVerified"])):
        raise ValueError("missing or invalid turn trial evidence")
    timing = p["pickerTiming"]
    calls = timing["calls"]
    if any(c["seat"] != slot["focalSeat"] for c in calls):
        raise ValueError("unexpected search by an opponent")
    availability = timing["availabilityBySeat"][slot["focalSeat"]]
    ops = timing["operations"]
    log = runs / digest(plan) / key / "child.log"
    clock = timing["turnClock"]
    if clock["limitsAboveBalance"] or clock["elapsedNanos"] != clock["chargedNanos"]:
        raise ValueError("invalid turn accounting")
    process = row["process"]
    return dict(slot=key, seed=slot["seed"], focalSeat=slot["focalSeat"], result=row["result"],
                planDigest=digest(plan), childSha256=row["childSha256"], progressSha256=p["progressSha256"],
                partialTailBytes=p["partialTailBytes"], verified=p["finalSearchVerified"],
                turnsObserved=p["turnsObserved"], nativeMatchNanos=process.get("nativeMatchNanos"),
                processSeconds=process["launchToReapSeconds"], gameTimeout=process["gameTimeout"],
                wallTimeout=process["wallTimeout"], workerTimeoutMessages=log.read_bytes().count(WAIT_HEADER),
                workerTimeouts=sum(w["count"] for w in ops["workerTimeouts"]),
                truncatedCalls=ops["truncatedCalls"], excludedAttempts=ops["excludedAttempts"],
                availability=availability, totals=coverage(calls, availability, decision_ms), clock=clock,
                missedBaselines=missed_baselines(calls),
                excesses=[dict(call=i, turn=c["turn"], excessNanos=c["turnClock"]["elapsedNanos"] - c["limitNanos"])
                          for i, c in enumerate(calls, 1) if c["limitNanos"] is not None
                          and c["turnClock"]["elapsedNanos"] > c["limitNanos"]])


def screen(games, *, base_at_four=False):
    """Compare the same two assignments per level. A timed-out prefix remains descriptive only."""
    groups = {}
    field = "decisionMs" if base_at_four else "turnMs"
    for decision, turn in BASE_AT_FOUR if base_at_four else TURN_TRIAL:
        level = decision if base_at_four else turn
        arm = sorted((g for g in games if g[field] == int(level)), key=lambda g: g["slot"])
        if [g["slot"] for g in arm] != ["1/1/candidate", "3/3/candidate"]:
            raise ValueError("missing or duplicate assignment")
        later = [g["totals"]["routes"].get("MAIN", {}).get("later", {}) for g in arm]
        seconds = sum(g["processSeconds"] for g in arm)
        complete = sum(g["result"]["status"] == "NORMAL" and g["verified"] for g in arm)
        usable = (complete == 2 and all(r.get("calls") for r in later)
                  and not any(g["workerTimeouts"] or g["workerTimeoutMessages"] or g["truncatedCalls"]
                              or g["excludedAttempts"] for g in arm))
        totals = {field: sum(g["totals"][field] for g in arm)
                  for field in ("returns", "paired", "deeper", "decided", "budgetSkips", "pauseSkips", "unscored")}
        groups[level] = dict(totals, normal=complete, usable=usable, processSeconds=seconds,
                             gamesPerHour=complete * 3600 / seconds,
                             pairedPerHour=totals["paired"] * 3600 / seconds if complete == 2 else None,
                             laterMain=[r.get("calls", 0) for r in later],
                             laterMainPaired=[r.get("paired", 0) for r in later])
        if base_at_four:
            groups[level]["fallbacks"] = sum(g["totals"]["comparisons"].get("FALLBACK", 0) for g in arm)
    if base_at_four:
        # The earlier throughput gate belongs only to the separate turn-allowance screen.
        return groups
    baseline = groups["2000"]
    for level, arm in groups.items():
        if level == "2000":
            continue
        if not (baseline["usable"] and arm["usable"]):
            arm["screen"] = "INCONCLUSIVE"
            continue
        diffs = [x - y for x, y in zip(arm["laterMainPaired"], baseline["laterMainPaired"], strict=True)]
        advance = min(diffs) >= 0 and sum(diffs) > 0 and arm["pairedPerHour"] >= baseline["pairedPerHour"]
        arm["screen"] = "ADVANCE" if advance else "NO_GAIN"
    return groups


def compare(root, *, base_at_four=False):
    lineup = load_json(LINEUP)
    reference = build_schedule(load_json(PLAN))["slots"]
    homes, games, starts = set(), [], {}
    baseline = None
    trials = BASE_AT_FOUR if base_at_four else TURN_TRIAL
    for block, settings in (("1", trials), ("3", reversed(trials))):
        for decision, level in settings:
            launch = root / (decision if base_at_four else level) / block
            plan = load_json(launch / "plan.json")
            schedule = build_schedule(plan)
            config = load_json(launch / "runs" / digest(plan) / "config.json")
            common, original, decks = inputs(config, launch.parent / "inspection.json", level, lineup, decision)
            record_home(homes, config)
            if baseline is None:
                baseline = common, original
            if ((common, original) != baseline or plan["decks"] != decks or plan["partition"] != "development"
                    or schedule["slots"] != reference):
                raise ValueError("runtime or assignment drift")
            slot, = [s for s in reference if s["id"] == f"{block}/{block}/candidate"]
            game = observe(launch, plan, schedule, slot, int(decision))
            start = game["result"]["startingSeat"]
            if start is None or starts.setdefault(block, start) != start:
                raise ValueError("unmatched starting seat")
            if base_at_four:
                game["decisionMs"] = int(decision)
            games.append(dict(turnMs=int(level), **game))
    if base_at_four:
        return dict(turnMs=4000, classPathDigest=digest([j["sha256"] for j in common["classPath"]]),
                    summary=screen(games, base_at_four=True), games=games)
    return dict(decisionMs=750, classPathDigest=digest([j["sha256"] for j in common["classPath"]]),
                summary=screen(games), games=games)


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("root", type=Path)
    parser.add_argument("--base-at-four", action="store_true", help="compare decision requests at a fixed 4 s")
    args = parser.parse_args()
    print(json.dumps(compare(args.root, base_at_four=args.base_at_four), indent=2, allow_nan=False))
