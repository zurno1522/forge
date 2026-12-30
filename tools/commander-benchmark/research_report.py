"""Summarize opt-in Commander research timings across verified development assignments."""
import argparse
from collections import Counter
import json
from pathlib import Path

from prepare_budget_trial import home_argument
from progress_report import summarize
from report import classify, parent_attempts
from resource_report import distribution, measurement
from run_slot import check_attempt, matched_clock
from schedule import build_schedule, digest, load_json

MS = 1_000_000


def pair_end(call):
    """End of scoring the first two candidates, measured from picker entry."""
    attempts = call["evidence"]["attempts"]
    if len(attempts) < 2 or any(not a["scored"] or a["round"] or a["candidate"] != i
                               for i, a in enumerate(attempts[:2])):
        return None
    return attempts[1]["work"]["startOffsetNanos"] + attempts[1]["nanos"]


def timing_summary(observations, version=None):
    """Keep overlapping intervals separate. Never join balances across games."""
    costs, sessions, copied, pairs, seats = [], [], [], [], []
    comparisons, reasons, skips, selections, plays = (Counter() for _ in range(5))
    for focal, timing in observations:
        turns = Counter()
        for c in timing["calls"]:
            nanos = c["turnClock"]["elapsedNanos"]
            turns[c["seat"], c["turn"]] += nanos
            costs.append((c, nanos))
            comparisons[c["comparison"]] += 1
            reasons[c["reason"]] += 1
            end = pair_end(c)
            if end is not None:
                pairs.append(end)
            for a in c["evidence"]["attempts"]:
                copied.extend(a["work"]["copiedChoices"])
        seats.extend(turns.values())
        sessions.extend(timing["priorityTimings"])
        activity = timing["availabilityBySeat"][focal]
        skips.update(activity["prioritySkips"])
        selections.update(activity["selections"])
        plays.update(activity["plays"])

    # A disabled deadline cannot prove whether an earlier stop would have changed a play.
    thresholds = []
    for base, turn in ((450, 2000), (1500, 4000)):
        past_base = past_extension = first_pair_late = 0
        for c, n in costs:
            requested = base * MS * (2 if c["mode"] == "END_STEP" else 1)
            past_base += n > requested
            past_extension += n > 2 * requested
            end = pair_end(c)
            first_pair_late += end is not None and end > 2 * requested
        thresholds.append(dict(baseMs=base, extendedMs=2 * base, turnMs=turn,
                               callsPastBase=past_base, callsPastExtension=past_extension,
                               firstPairsPastExtension=first_pair_late,
                               activeSeatTurnsPastBudget=sum(t > turn * MS for t in seats)))
    attempts = [a for c, _ in costs for a in c["evidence"]["attempts"]]
    affected = [a for a in attempts if any(s["workerTimeouts"] for s in a["work"]["copiedChoices"])]
    signals = {}
    if version in ("COMMANDER_PROGRESS_V15", "COMMANDER_PROGRESS_V16", "COMMANDER_PROGRESS_V17"):
        signals = dict(copiedWorkerExpiries=sum(s["workerExpiries"] for s in copied),
                       copiedPriorityExpiries=sum(s["priorityExpiries"] for s in copied),
                       copiedWorkerErrors=sum(s["workerErrors"] for s in copied),
                       copiedInterruptedWaits=sum(s["interruptedWaits"] for s in copied))
    return dict(**signals, attemptsWithWorkerTimeout=len(affected),
                scoredAttemptsWithWorkerTimeout=sum(a["scored"] for a in affected),
                rolloutNanos=distribution(a["nanos"] for a in attempts),
                unscoredAttempts=sum(not a["scored"] for a in attempts),
                budgetSkips=sum(n for k, n in skips.items() if k.endswith("_BUDGET")),
                pauseSkips=sum(n for k, n in skips.items() if k.endswith("_PAUSED")),
                focalPriorityPastFiveSeconds=sum(s["timeoutSeconds"] == 90 and s["elapsedNanos"] > 5000 * MS
                                                 for s in sessions),
                copiedChoicesPastTwoSeconds=sum(s["elapsedNanos"] > 2000 * MS for s in copied),
                searchNanos=distribution(n for _, n in costs),
                recommendationNanos=distribution(n for c, n in costs if c["decided"]),
                firstPairNanos=distribution(pairs), activeSeatTurnNanos=distribution(seats),
                totalSearchNanos=sum(seats), thresholds=thresholds,
                priorityNanosByCeilingSeconds={str(limit): distribution(
                    s["elapsedNanos"] for s in sessions if s["timeoutSeconds"] == limit) for limit in (5, 90)},
                copiedChoiceNanos=distribution(s["elapsedNanos"] for s in copied),
                copiedWorkerTimeouts=sum(s["workerTimeouts"] for s in copied),
                truncatedCalls=sum(c["evidence"]["truncated"] for c, _ in costs),
                comparisons=comparisons, reasons=reasons, prioritySkips=skips,
                selections=selections, plays=plays)


def failures(timing):
    """A failed sample and the eventual live submission have separate outcomes."""
    return [dict(call=n, turn=c["turn"], mode=c["mode"], round=a["round"], candidate=a["candidate"],
                 failure=a["work"]["failure"], searchReason=c["reason"], disposition=c["disposition"])
            for n, c in enumerate(timing["calls"], 1)
            for a in c["evidence"]["attempts"] if not a["scored"]]


def worker_waits(timing):
    """Index from one for calls, from zero for local attempt and choice indices."""
    return [dict(call=n, turn=call["turn"], mode=call["mode"], reason=call["reason"],
                 round=a["round"], candidate=a["candidate"], scored=a["scored"], choice=i, **sample)
            for n, call in enumerate(timing["calls"], 1)
            for a in call["evidence"]["attempts"]
            for i, sample in enumerate(a["work"]["copiedChoices"]) if sample["workerTimeouts"]]


def load_run(root):
    plan = load_json(root / "plan.json")
    runs = root / "runs"
    schedule = build_schedule(plan)
    config = load_json(runs / digest(plan) / "config.json")
    args = config["javaCommand"]
    if (plan["partition"] != "development" or plan["condition"] != "H/M"
            or [s for s in args if s.startswith("-Dforge.benchmark.turnClock")] not in (
                ["-Dforge.benchmark.turnClock=research"], ["-Dforge.benchmark.turnClock=matched"],
                ["-Dforge.benchmark.turnClock=scans"])
            or (config["gameSeconds"], config["wallSeconds"]) != (900, 960)):
        raise ValueError("expected a development H/M research run with 900/960 s watchdogs")
    # Ignore only the isolated JVM home and the derived plan digest.
    common = dict(config, javaCommand=[s for s in args if s != home_argument(args)])
    family = digest(dict(plan, executionConfigDigest=digest(common)))
    games = {g["id"]: g for g in summarize(plan, runs)["games"]}
    receipts = parent_attempts(schedule, runs)
    slots = {s["id"]: s for s in schedule["slots"]}
    return family, config, slots, games, receipts


def observations(assignments, *, paired=False):
    family, host, version = None, None, None
    roots, games, complete, seen = {}, [], [], set()
    for root, key in assignments:
        root = Path(root).resolve()
        if root not in roots:
            roots[root] = load_run(root)
        group, config, slots, records, receipts = roots[root]
        if family is not None and group != family:
            raise ValueError("different plan, runtime or configuration")
        family = group
        if key in seen or key not in slots or (not paired and not key.endswith("/candidate")):
            raise ValueError("expected distinct scheduled slots for this review")
        seen.add(key)
        slot, game = slots[key], records[key]
        progress = game["progress"]
        row = dict(slot=key, seed=slot["seed"], focalSeat=slot["focalSeat"], status=game["status"],
                   finalSearchVerified=False)
        if slot["arm"] == "candidate":
            row["timing"] = None
        if paired:
            row.update(focalOutcome="unknown", focalPriorityNanos=None, opponentPriorityNanos=None)
        games.append(row)
        if key not in receipts:
            continue
        receipt = receipts[key]
        base = root / "runs" / receipt["planDigest"]
        scope = load_json(base / key / "assignment.json").get("serviceScope")
        result = check_attempt(base, config, slot, receipt, scope)
        limits = receipt["process"]["host"]
        if not isinstance(limits, dict) or not limits or (host is not None and host != limits):
            raise ValueError("missing or different host limits")
        host = limits
        row.update(planDigest=receipt["planDigest"], result=result,
                   process=measurement(receipt["process"], game["status"]))
        if paired:
            row["focalOutcome"] = classify(result, slot["focalSeat"])
        if game["status"] == "NORMAL" and not (progress and progress["finalSearchVerified"]):
            raise ValueError("normal game lacks final research timing")
        if progress and progress["lastSnapshot"]:
            observed_version = progress["lastSnapshot"]["version"]
            if version is not None and version != observed_version:
                raise ValueError("different research progress versions")
            version = observed_version
            if "mainScansBySeat" in progress:
                row["mainScansBySeat"] = progress["mainScansBySeat"]
                row["scanScope"] = "GAME" if progress["finalSearchVerified"] else "PREFIX"
            timing = progress["pickerTiming"]
            if slot["arm"] == "candidate":
                row["timing"] = timing_summary([(slot["focalSeat"], timing)], version)
                row["workerWaits"] = worker_waits(timing)
            row.update(progressSha256=progress["progressSha256"], turnsObserved=progress["turnsObserved"],
                       partialTailBytes=progress["partialTailBytes"], finalSearchVerified=progress["finalSearchVerified"])
            if paired:
                sessions = timing["priorityTimings"]
                row["focalPriorityNanos"] = distribution(
                    s["elapsedNanos"] for s in sessions if s["seat"] == slot["focalSeat"])
                row["opponentPriorityNanos"] = distribution(
                    s["elapsedNanos"] for s in sessions if s["seat"] != slot["focalSeat"])
            if slot["arm"] == "candidate" and version in {"COMMANDER_PROGRESS_V14", "COMMANDER_PROGRESS_V15", "COMMANDER_PROGRESS_V16", "COMMANDER_PROGRESS_V17"}:
                row["failedSamples"] = failures(timing)
            if not paired and progress["finalSearchVerified"]:
                complete.append((slot["focalSeat"], timing))
    if not games:
        raise ValueError("no assignments")
    return family, host, version, games, complete, matched_clock(config)


def report(assignments):
    family, host, version, games, complete, _ = observations(assignments)
    return dict(version="COMMANDER_RESEARCH_TIMING_V1", familyDigest=family, host=host,
                **({"progressVersion": version} if version in {"COMMANDER_PROGRESS_V14", "COMMANDER_PROGRESS_V15", "COMMANDER_PROGRESS_V16", "COMMANDER_PROGRESS_V17"} else {}),
                pastPriorGameLimit=sum(g["process"]["match"] > 180 for g in games if g["finalSearchVerified"]),
                pastPriorProcessLimit=sum(g["process"]["wall"] > 240 for g in games if "process" in g),
                gameSeconds=900, wallSeconds=960, copiedAiCeilingSeconds=2,
                statuses=Counter(g["status"] for g in games), verifiedGames=len(complete),
                verifiedTiming=timing_summary(complete, version),
                nativeMatchSeconds=distribution(g["process"]["match"] for g in games if g["finalSearchVerified"]),
                launchToReapSeconds=distribution(g["process"]["wall"] for g in games if "process" in g),
                games=games)


def paired_report(pairs):
    """Review requested H/M pairs under the registered research clock."""
    assignments = [(root, f"{key}/{arm}") for control, candidate, key in pairs
                   for arm, root in (("control", control), ("candidate", candidate))]
    family, host, version, games, _, matched = observations(assignments, paired=True)
    rows = []
    for control, candidate in zip(games[::2], games[1::2]):
        starts = [g.get("result", {}).get("startingSeat") for g in (control, candidate)]
        rows.append(dict(assignment=control["slot"].rsplit("/", 1)[0],
                         verified=control["finalSearchVerified"] and candidate["finalSearchVerified"],
                         sameStart=None if None in starts else starts[0] == starts[1],
                         control=control, candidate=candidate))
    return dict(version="COMMANDER_RESEARCH_PAIRS_V2" if matched else "COMMANDER_RESEARCH_PAIRS_V1", familyDigest=family, host=host,
                progressVersion=version, focalPrioritySeconds={"control": 90 if matched else 5, "candidate": 90},
                contrast="POLICY_EQUAL_CEILINGS" if matched else "POLICY_AND_TIME", assignedPairs=len(rows), verifiedPairs=sum(r["verified"] for r in rows),
                blocks=len({r["control"]["seed"] for r in rows}),
                statuses={arm: Counter(r[arm]["status"] for r in rows) for arm in ("control", "candidate")},
                pairs=rows)


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    mode = parser.add_mutually_exclusive_group(required=True)
    mode.add_argument("--pair", nargs=3, action="append", metavar=("CONTROL_ROOT", "CANDIDATE_ROOT", "BLOCK/ROTATION"))
    mode.add_argument("--run", nargs=2, action="append", metavar=("ROOT", "SLOT"))
    args = parser.parse_args()
    try:
        result = paired_report(args.pair) if args.pair else report(args.run)
        print(json.dumps(result, indent=2, allow_nan=False))
    except (OSError, KeyError, ValueError, TypeError, AttributeError, OverflowError) as error:
        parser.exit(2, f"Research review stopped: {error}\n")
