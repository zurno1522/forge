"""Correlate one closed V11 game with a local ReadLive extraction."""
from collections import Counter, defaultdict
import json
from pathlib import Path
import sys
from typing import NamedTuple

from attribute import category, CATEGORIES, PICKER
from check import Marker
from linkage import Turn, anchors, link

CALLERS = {"MAIN": "rolloutMain", "ATTACK": "rolloutAttack", "BLOCKED": "rolloutBlocked",
           "RESPOND": "rolloutRespond", "END_STEP": "rolloutEndStep"}


class Event(NamedTuple):
    begin: int
    end: int
    thread: int
    fields: list[str]


def read(path):
    data = defaultdict(list)
    with path.open() as source:
        for number, line in enumerate(source):
            if line.startswith("END "):
                if line.strip() != f"END {number}" or source.readline():
                    raise ValueError("inconsistent event count")
                return data
            kind, begin, end, thread, *fields = line.split()
            data[kind].append(Event(int(begin), int(end), int(thread), fields))
    raise ValueError("incomplete JFR extraction")


def turn_windows(progress, clocks):
    ordered = sorted(clocks)
    if (len(ordered) != len(progress) + 1 or ordered[0].fields[0] != "-1"
            or not progress or progress[-1]["kind"] != "MATCH_END"):
        raise ValueError("incomplete clock trace")
    if any(a.end >= b.begin for a, b in zip(ordered, ordered[1:])):
        raise ValueError("overlapping turn clock markers")
    for row, event in zip(progress, ordered[1:]):
        if [str(row["turn"]), str(row["elapsedNanos"])] != event.fields[:2]:
            raise ValueError("clock does not match progress")
    return [Turn(int(a.fields[0]), a.end, b.begin) for a, b in zip(ordered[1:], ordered[2:])]


def overlap(event, start, end):
    return max(0, min(event.end, end) - max(event.begin, start))


def subwork(group, frames):
    """Follow the outer attack decision even when it simulates another combat."""
    if group == "state":
        index = next(i for i, frame in enumerate(frames) if CATEGORIES.get(frame) == group)
        if index and frames[index - 1] == "forge.game.GameAction.checkStaticAbilities":
            return "staticChecks"
        return "otherState"
    if group == "attackers":
        outer = "forge.ai.AiController.declareAttackers"
        attack = "forge.ai.AiAttackController."
        boundary = next(i for i, frame in enumerate(frames) if CATEGORIES.get(frame) == group)
        i = max((j for j in range(boundary) if frames[j] == outer), default=-1)
        if i > 0:
            if frames[i - 1] == attack + "<init>":
                while i and frames[i - 1] == attack + "<init>":
                    i -= 1
                if i and frames[i - 1] == attack + "choosePreferredDefenderPlayer":
                    return "chooseDefender"
                return "otherAttack"
            if i >= 2 and frames[i - 1] == attack + "declareAttackers" and frames[i - 2] == attack + "notNeededAsBlockers":
                if "forge.ai.ComputerUtil.predictNextCombat" in frames[:i - 2]:
                    return "reservePrediction"
                return "otherReserve"
        return "otherAttack"
    return None


def defender_branch(frames):
    """Follow the forecast initiated by this defender rating, ignoring nested questions."""
    choice = "forge.ai.AiAttackController.choosePreferredDefenderPlayer"
    prefix = "forge.ai.ComputerUtil."
    path = list(reversed(frames))
    path = path[path.index(choice) + 1:]
    if not path or path[0] != prefix + "evaluateBoardPosition":
        return "otherDefender"
    compute = prefix + "evaluateBoardPositionChanged"
    if compute not in path:
        return "boardLookup"
    forecast = path[path.index(compute) + 1:]
    if forecast[:2] != [prefix + "predictNextCombatsRemainingLife", prefix + "predictNextCombat"]:
        return "boardOnly"
    if forecast[2:4] == [prefix + "buildPredictedCombat", "forge.ai.AiBlockController.assignBlockersForCombat"]:
        return "boardBlocking"
    return "boardPredictionOther"


def static_branch(frames):
    """Take the next named operation under the check, skipping overloads."""
    root = next(i for i, frame in enumerate(frames) if CATEGORIES.get(frame) == "state")
    path = list(reversed(frames[:root]))
    check = "forge.game.GameAction.checkStaticAbilities"
    while path and path[0] == check:
        path.pop(0)
    if path[:1] == ["forge.game.Game.forEachCardInGame"]:
        return "cardScan"
    if path[:1] != ["forge.game.staticability.StaticAbility.applyContinuousAbilityBefore"]:
        return "otherStatic"
    effect = "forge.game.staticability.StaticAbilityContinuous."
    if path[1:3] != [effect + "applyContinuousAbility", effect + "getAffectedCards"]:
        return "otherContinuous"
    if path[3:4] == ["forge.game.card.CardLists.getValidCards"]:
        return "filterAffected"
    return "otherAffected"


def analyze(identity, bounds, mode, data):
    first, last = bounds
    start, end, thread = first.end, last.begin, first.thread
    samples = [e for e in data["jdk.ExecutionSample"] if start < e.begin < end]
    counts, detail, branches = Counter(), Counter(), Counter()
    for sample in samples:
        if sample.thread == thread:
            if "INCOMPLETE" in sample.fields:
                raise ValueError("truncated caller sample")
            caller = CALLERS[mode]
            if PICKER + caller not in sample.fields:
                raise ValueError("rollout mode disagrees with caller")
            for helper in ("advanceTurn", "withOpponentTurn"):
                if PICKER + helper in sample.fields:
                    caller = helper
                    break
            group = category(sample.fields, caller)
            counts[group] += 1
            sub = subwork(group, sample.fields)
            if sub:
                detail[sub] += 1
                if sub == "chooseDefender":
                    branches[defender_branch(sample.fields)] += 1
                elif sub == "staticChecks":
                    branches[static_branch(sample.fields)] += 1
    parks = sum(overlap(e, start, end) for e in data["jdk.ThreadPark"] if e.thread == thread)
    gc = sum(overlap(e, start, end) for e in data["jdk.GCPhasePause"])
    workers = Counter()
    linked = set()
    for wait in data["forge.EvaluationWait"]:
        if wait.thread != thread or not start < wait.begin <= wait.end < end:
            continue
        worker, copied, returned = wait.fields[:3]
        pool = worker == "-1"
        kind = "attack" if pool else "eval"
        frame = ("forge.ai.AiAttackController.declareAttackers" if pool
                 else "forge.ai.AiController.chooseSpellAbilitiesToPlayFromList")
        starts = [e for e in data["jdk.ThreadStart"] if e.fields[0] == str(thread)
                  and frame in e.fields and start < e.begin < wait.end
                  and (wait.begin < e.begin if pool else str(e.thread) == worker)]
        if copied != "true" or not starts or (not pool and len(starts) != 1):
            workers["unmatchedWaits"] += 1
            continue
        for launch in starts:
            if launch.thread in linked:
                raise ValueError("worker matched multiple times")
            linked.add(launch.thread)
        workers[kind + "Waits"] += 1
        workers[kind + "WaitNanos"] += wait.end - wait.begin
        workers[kind + "Starts"] += len(starts)
        if returned != "true":
            workers[kind + "Exceptions"] += 1
        for launch in starts:
            workers[kind + "Samples"] += sum(
                max(launch.begin, wait.begin) < e.begin < wait.end and e.thread == launch.thread
                and "INCOMPLETE" not in e.fields for e in samples)
    workers["otherThreadSamples"] = sum(e.thread != thread for e in samples) - sum(
        workers[k + "Samples"] for k in ("eval", "attack"))
    result = dict(identity=list(identity), mode=mode, duration=last.offset - first.offset,
                caller=dict(counts), detail=dict(detail), parks=parks, gc=gc, workers=dict(workers))
    if branches:
        result["branches"] = dict(branches)
    return result


def report(directory):
    sys.path.insert(0, "tools/commander-benchmark")
    from progress_report import summarize
    from schedule import digest, load_json
    from runtime_inputs import file_hash

    plan = load_json(directory / "plan.json")
    game, = [g for g in summarize(plan, directory / "runs")["games"] if g["status"] != "MISSING_RECEIPT"]
    p = game["progress"]
    if (game["status"] != "NORMAL" or not p["finalSearchVerified"]
            or p["lastSnapshot"]["version"] != "COMMANDER_PROGRESS_V11"):
        raise ValueError("incomplete game")
    path = directory / "runs" / digest(plan) / game["id"] / "progress.jsonl"
    timing = p["pickerTiming"]
    if any(timing["operations"][k] for k in ("interruptedCalls", "truncatedCalls", "excludedAttempts")):
        raise ValueError("incomplete operation evidence")
    calls = timing["calls"]
    lookup = anchors(calls)
    receipt = load_json(path.with_name("attempt.json"))
    out = dict(slot=game["id"], planDigest=digest(plan), progressSha256=p["progressSha256"],
               result=receipt["result"], childSha256=receipt["childSha256"],
               turns=p["turnsObserved"], matchNanos=p["lastSnapshot"]["elapsedNanos"], calls=len(calls),
               decided=sum(c["decided"] for c in calls), rollouts=sum(c["rollouts"] for c in calls),
               advances=len(lookup) // 2, stops=dict(Counter(c["reason"] for c in calls)))
    out["stoppedAt"] = dict(Counter(row["stopSite"] for row in timing["operations"]["crossings"]))
    out["advanceNanos"] = 0
    details = {}
    for call in calls:
        for attempt in call["evidence"]["attempts"]:
            work = attempt["work"]
            checks = work["checks"]
            for previous, check in zip(checks, checks[1:]):
                if check["site"] != "AFTER_ADVANCE":
                    continue
                offset = check["offsetNanos"]
                end = work["startOffsetNanos"] + offset
                key = lookup[call["turn"], "close", offset]
                out["advanceNanos"] += offset - previous["offsetNanos"]
                details[key] = dict(mode=call["mode"], limitExcess=max(0, end - call["limitNanos"]),
                                    turnExcess=max(0, end - call["turnClock"]["remainingNanos"]))
    out["advanceLimitExcess"] = sum(item["limitExcess"] for item in details.values())
    out["advanceTurnExcess"] = sum(item["turnExcess"] for item in details.values())
    config = load_json(directory / "config.json")
    if digest(config) != plan["executionConfigDigest"]:
        raise ValueError("configuration mismatch")
    profile = any(cmd.startswith("-XX:StartFlightRecording=") for cmd in config["javaCommand"])
    if profile != (directory / "run.jfr").is_file():
        raise ValueError("recording does not match configuration")
    if profile:
        data = read(directory / "events.txt")
        progress = [json.loads(line) for line in path.read_text().splitlines()]
        turns = turn_windows(progress, data["forge.Clock"])
        markers = [Marker(e.begin, e.end, e.fields[0], int(e.fields[1]), e.thread)
                   for e in data["forge.AdvanceBoundary"]]
        matched = link(lookup, turns, markers)
        out["jfrSha256"] = file_hash(directory / "run.jfr")
        out["intervals"] = [dict(analyze(key, pair, details[key]["mode"], data), **details[key])
                            for key, pair in matched.items()]
        if sum(row["duration"] for row in out["intervals"]) != out["advanceNanos"]:
            raise ValueError("time does not reconcile")
    print(json.dumps(out, indent=2))


if __name__ == "__main__":
    report(Path(sys.argv[1]))
