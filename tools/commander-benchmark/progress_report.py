"""Review per-turn child diagnostics without changing the parent disposition."""
import argparse
import hashlib
import json
from pathlib import Path

import candidate_scans
import picker_evidence
import rollout_stages
import search_availability
import operation_timing
import search_work
import turn_clock
from picker_cost import interval, summarize_calls
from prepare_budget_trial import frozen_trial
from report import parent_attempts, valid_seat
from run_slot import check_activity, check_attempt
from schedule import build_schedule, digest, load_json, unique_fields
from search_report import COUNTERS

CLOCK_POLICIES = {"COMMANDER_PROGRESS_V7": ("reference", "bounded"), "COMMANDER_PROGRESS_V8": ("guarded",),
                  "COMMANDER_PROGRESS_V9": turn_clock.WORKLOAD_V9, "COMMANDER_PROGRESS_V10": turn_clock.PAIR,
                  "COMMANDER_PROGRESS_V11": ("operations",), "COMMANDER_PROGRESS_V12": ("minimum200",),
                  "COMMANDER_PROGRESS_V13": ("research",), "COMMANDER_PROGRESS_V14": ("research",),
                  "COMMANDER_PROGRESS_V15": ("research",), "COMMANDER_PROGRESS_V16": ("matched",),
                  "COMMANDER_PROGRESS_V17": ("scans",)}
WORK = {"COMMANDER_PROGRESS_V6"} | CLOCK_POLICIES.keys()
AVAILABILITY = {"COMMANDER_PROGRESS_V5"} | WORK
EVIDENCE = {"COMMANDER_PROGRESS_V4"} | AVAILABILITY
STAGED = {"COMMANDER_PROGRESS_V3"} | EVIDENCE
VERSIONS = STAGED | {"COMMANDER_PROGRESS_V1", "COMMANDER_PROGRESS_V2"}
FIELDS = {"version", "planDigest", "id", "kind", "turn", "seat", "elapsedNanos",
          "priorWriteNanos", "activity"}


def count(value):
    if type(value) is not int or not 0 <= value < 2**63:
        raise ValueError("invalid progress counter")
    return value


def check_counters(rows, slot, previous, calls, turn, elapsed, staged, evidence=False,
                   availability=None, work=False, clock=None, sessions=None, version=None, scans=None):
    check_activity(rows, slot)
    current = {}
    fields = {"seat", "priorityCalls", "search"}
    if calls is not None:
        fields.add("pickerCalls")
    if availability is not None:
        fields.add("availability")
    if clock in turn_clock.RESEARCH:
        fields.add("priorityTimings")
    if clock == "scans":
        fields.add("mainScans")
    priority_time = 0
    first_call = len(calls) if clock else 0
    for row in rows:
        seat, search = row["seat"], row["search"]
        if (row.keys() != fields
                or search.keys() != {*COUNTERS, "returnedReasons"}):
            raise ValueError("unexpected progress activity fields")
        totals = {key: count(search[key]) for key in COUNTERS}
        totals["priorityCalls"] = count(row["priorityCalls"])
        for reason, n in search["returnedReasons"].items():
            totals["reason:" + reason] = count(n)
        if any(totals.get(k, 0) < n for k, n in previous.get(seat, {}).items()):
            raise ValueError("progress counters decreased")
        if calls is not None:
            prior = previous.get(seat, {})
            observed = interval(row, prior, totals, turn, elapsed, staged=staged, evidence=evidence, work=work, clock=clock)
            if availability is not None:
                if seat not in availability:
                    availability[seat] = search_availability.seat_totals()
                delta = totals["priorityCalls"] - prior.get("priorityCalls", 0)
                search_availability.reconcile(row["availability"], observed, delta, availability[seat],
                                              minimum=clock == "minimum200")
            if clock in turn_clock.RESEARCH:
                if clock == "scans":
                    scans.record(row, slot["policies"][seat - 1], delta)
                samples = row["priorityTimings"]
                extended = seat == slot["focalSeat"] if clock in turn_clock.MATCHED else slot["policies"][seat - 1] == "M"
                ceiling = 90 if extended else 5
                if (not isinstance(samples, list) or len(samples) != delta
                        or any(not isinstance(s, dict) or s.keys() != {"elapsedNanos", "timeoutSeconds"}
                               or count(s["timeoutSeconds"]) != ceiling for s in samples)):
                    raise ValueError("invalid priority timing or ceiling")
                duration = sum(count(s["elapsedNanos"]) for s in samples)
                if duration < sum(c["turnClock"]["elapsedNanos"] for c in observed if c["mode"] != "ATTACK"):
                    raise ValueError("priority time excludes search")
                priority_time += duration
                sessions.extend(dict(s, seat=seat, turn=turn) for s in samples)
                for call in observed:
                    search_work.check_research_attempts(call, version)
            if clock in turn_clock.PAIR:
                for call in observed:
                    eligible = (call["disposition"]["route"] == "MAIN" and call["evidence"]["candidates"] == 2
                                and call["firstNanos"] is not None)
                    if eligible != ("firstLimitNanos" in call):
                        raise ValueError("pair deadline disagrees with controller route")
            calls.extend(observed)
        current[seat] = totals
    if priority_time > elapsed:
        raise ValueError("priority time exceeds interval")
    if clock and sum(c["turnClock"]["elapsedNanos"] for c in calls[first_call:]) > elapsed:
        raise ValueError("combined controller time exceeds turn interval")
    return current


def read_progress(path, plan_id, slot, start, terminal=None, *, discovery=None):
    """Accept only newline-terminated observations. An interrupted final write is unknown."""
    sha = hashlib.sha256()
    turns = elapsed = cost = tail = 0
    previous = {}
    last = None
    calls = availability = None
    sessions = []
    scans = candidate_scans.ScanIntervals(discovery)
    finished = False
    with path.open("rb") as stream:
        for line in stream:
            sha.update(line)
            if finished:
                raise ValueError("data after final progress snapshot")
            if not line.endswith(b"\n"):
                tail = len(line)
                break
            row = json.loads(line, object_pairs_hook=unique_fields)
            timed = isinstance(row, dict) and row.get("version") in CLOCK_POLICIES
            fields = FIELDS | {"clockPolicy"} if timed else FIELDS
            if timed and row["version"] in ("COMMANDER_PROGRESS_V16", "COMMANDER_PROGRESS_V17"):
                fields = fields | {"focalSeat"}
                if not valid_seat(row.get("focalSeat")) or row["focalSeat"] != slot["focalSeat"]:
                    raise ValueError("wrong focal seat in matched progress")
            if (not isinstance(row, dict) or row.keys() != fields
                    or (timed and row["clockPolicy"] not in CLOCK_POLICIES[row["version"]])
                    or (last and last.get("clockPolicy") != row.get("clockPolicy"))
                    or row["version"] not in VERSIONS
                    or (last and last["version"] != row["version"])
                    or row["planDigest"] != plan_id or row["id"] != slot["id"]):
                raise ValueError("unexpected or foreign progress snapshot")
            now, written = count(row["elapsedNanos"]), count(row["priorWriteNanos"])
            if now < elapsed or written < cost or written - cost > now - elapsed or (not last and written):
                raise ValueError("inconsistent progress clocks")
            if last is None and row["version"] != "COMMANDER_PROGRESS_V1":
                calls = []
                if row["version"] in AVAILABILITY:
                    availability = {}
            previous = check_counters(row["activity"], slot, previous, calls, turns, now - elapsed,
                                      row["version"] in STAGED,
                                      row["version"] in EVIDENCE, availability, row["version"] in WORK,
                                      row.get("clockPolicy"), sessions, row["version"], scans)
            elapsed, cost = now, written
            turn, seat = count(row["turn"]), count(row["seat"])
            if row["kind"] == "TURN_BEGAN":
                turns += 1
                if turn != turns or not valid_seat(seat) or (turn == 1 and start != seat):
                    raise ValueError("inconsistent turn or starting seat")
            elif row["kind"] == "MATCH_END" and turn == seat == 0:
                finished = True
                if (start is not None) != bool(turns):
                    raise ValueError("inconsistent first turn evidence")
                if terminal is not None:
                    expected = {r["seat"]: r["search"] for r in terminal["activity"]}
                    actual = {r["seat"]: r["search"] for r in row["activity"]}
                    if now != terminal["nativeMatchNanos"] or expected != actual:
                        raise ValueError("final progress disagrees with verified child")
            else:
                raise ValueError("invalid progress event")
            last = row
    result = {"progressSha256": sha.hexdigest(), "partialTailBytes": tail, "turnsObserved": turns,
              "finalSearchVerified": finished and terminal is not None, "lastSnapshot": last}
    if calls is not None:
        result["pickerTiming"] = summarize_calls(calls)
        if availability is not None:
            result["pickerTiming"]["availabilityBySeat"] = availability
        if last["version"] in CLOCK_POLICIES:
            result["pickerTiming"]["turnClock"] = turn_clock.summarize(calls, last["clockPolicy"])
        if last["version"] in WORK:
            result["pickerTiming"]["work"] = search_work.summarize(calls)
        if last.get("clockPolicy") in turn_clock.RESEARCH:
            result["pickerTiming"]["priorityTimings"] = sessions
        if last["version"] == "COMMANDER_PROGRESS_V17":
            result["mainScansBySeat"] = scans.by_seat()
        if last.get("clockPolicy") in turn_clock.OPERATIONS:
            result["pickerTiming"]["operations"] = operation_timing.summarize(calls)
        if last["version"] in EVIDENCE:
            result["pickerTiming"]["comparisons"] = picker_evidence.summarize(calls)
        if last["version"] in STAGED:
            result["pickerTiming"]["stagesByStatus"] = rollout_stages.summarize(calls)
    return result


def registered_profile(work, config):
    with (work / "child.jsonl").open("rb") as stream:
        registration = json.loads(stream.readline(), object_pairs_hook=unique_fields)
    properties = registration["participants"][0]["properties"]
    if digest(properties) != config["propertiesDigest"]:
        raise ValueError("unexpected clock profile")
    return properties


def summarize(plan, runs):
    schedule = build_schedule(plan)
    plan_id = schedule["planDigest"]
    base = runs.resolve() / plan_id
    config = load_json(base / "config.json")
    if digest(config) != plan["executionConfigDigest"]:
        raise ValueError("frozen configuration differs from plan")
    option = "-Dforge.benchmark.turnClock="
    policies = [arg[len(option):] for arg in config["javaCommand"] if arg.startswith(option)]
    decision, turn = frozen_trial(config["javaCommand"])
    attempts = parent_attempts(schedule, runs)
    games = []
    for slot in schedule["slots"]:
        key = slot["id"]
        receipt = attempts.get(key)
        status = receipt["result"]["status"] if receipt else "MISSING_RECEIPT"
        game = {"id": key, "status": status, "progress": None}
        games.append(game)
        work = base / key
        path = work / "progress.jsonl"
        if status not in ("NORMAL", "TIMEOUT", "CHILD_FAILURE", "EVALUATION_ABANDONED") or not path.is_file():
            continue
        scope = load_json(work / "assignment.json").get("serviceScope")
        check_attempt(base, config, slot, receipt, scope)
        process = receipt["process"]
        if process["launchToGameSeconds"] is None:
            raise ValueError("progress without game release")
        terminal = None
        if status == "NORMAL":
            terminal = json.loads((work / "child.jsonl").read_bytes().splitlines()[-1],
                                  object_pairs_hook=unique_fields)
        properties = registered_profile(work, config) if policies == ["scans"] else None
        discovery = candidate_scans.enabled(properties) if properties is not None else None
        progress = read_progress(path, plan_id, slot, receipt["result"]["startingSeat"], terminal,
                                 discovery=discovery)
        last = progress["lastSnapshot"]
        if last and policies != ([last["clockPolicy"]] if "clockPolicy" in last else []):
            raise ValueError("progress clock disagrees with frozen command")
        if last and policies and (decision or progress["pickerTiming"]["calls"]):
            if properties is None:
                properties = registered_profile(work, config)
            if decision and (properties["FLAT_MC_DECISION_BUDGET_MS"] != decision
                             or properties["FLAT_MC_TURN_BUDGET_MS"] != (turn or "2000")):
                raise ValueError("registered trial budget differs from frozen command")
            turn_clock.check_profile(progress["pickerTiming"]["calls"], properties, last["clockPolicy"])
        window = process["launchToReapSeconds"] - process["launchToGameSeconds"]
        if last and last["elapsedNanos"] / 1e9 > window + 1e-6:
            raise ValueError("progress exceeds parent release window")
        game["progress"] = progress
    return {"version": "COMMANDER_PROGRESS_REPORT_V1", "planDigest": plan_id, "games": games}


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("plan", type=Path)
    parser.add_argument("runs", type=Path)
    args = parser.parse_args()
    try:
        print(json.dumps(summarize(load_json(args.plan), args.runs), indent=2, allow_nan=False))
    except (OSError, KeyError, ValueError, TypeError, AttributeError, OverflowError) as error:
        parser.exit(2, f"Progress review stopped: {error}\n")
