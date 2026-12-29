"""Review returned search decisions and separately count capped diagnostics in development logs."""
import argparse
from collections import Counter
import hashlib
import json
import re
from pathlib import Path

from report import parent_attempts
from run_slot import verified_result
from schedule import build_schedule, digest, load_json

COUNTERS = ("started", "returned", "rollouts", "decidedByRollouts")
FAILURE_PREFIX = b"Flat Monte Carlo rollout failed, using the heuristic choice instead: "


EVALUATION_MARKER = b"AI eval thread at timeout:"
ABILITY_FRAME = re.compile(rb"\tat forge\.ai\.ability\.([A-Za-z0-9_$]+)\.")
WAIT_HEADER = b"java.util.concurrent.TimeoutException"
WAIT_FRAME = re.compile(rb"\tat (?:java\.base/)?([\w.$]+)\([^()\r\n]+\)")
MAX_WAIT_FRAMES = 128


def evaluation_caller(stack):
    """Classify only a contiguous wait trace ending at the benchmark entry point."""
    if (not stack or stack[:2] != [b"java.util.concurrent.FutureTask.get",
                                   b"forge.ai.AiController.chooseSpellAbilitiesToPlayFromList"]
            or stack[-1] != b"forge.view.CommanderBenchmarkChild.main"):
        return "UNKNOWN"
    # A rollout can itself be nested under mainLoopStep. Inspect the innermost
    # player decision and only known contiguous guard frames in its caller path.
    for i, decision in enumerate(stack[:-1]):
        if decision in (b"forge.ai.PlayerControllerAi.chooseSpellAbilityToPlay",
                        b"forge.ai.PlayerControllerAi.chooseSpellAbilityToPlayWithContext"):
            path = stack[i + 1:]
            if path[0] == b"forge.game.phase.PhaseHandler.mainLoopStep":
                return "MAIN_LOOP"
            guard = b"forge.ai.simulation.RolloutGuard.choose"
            if path[:2] == [b"forge.ai.simulation.RolloutGuard.observeChoice", guard]:
                path = path[2:]
            elif path[0] == guard:
                path = path[1:]
            if path[0] in (b"forge.ai.simulation.FlatMonteCarloPicker.playOut",
                           b"forge.ai.simulation.FlatMonteCarloPicker.playOutResponding"):
                return "ROLLOUT"
            break
    return "UNKNOWN"


def log_diagnostics(path, include_evaluations, *, evaluation_callers=False):
    # Optional local observations only. The parent authenticates child.jsonl, not child.log.
    failures = 0
    samples = []
    frames = None
    waiting = None
    try:
        with path.open("rb") as stream:
            for line in stream:
                failures += line.startswith(FAILURE_PREFIX)
                if not (include_evaluations or evaluation_callers):
                    continue
                text = line.rstrip(b"\r\n")
                if text == EVALUATION_MARKER:
                    frames = {"frames": 0, "firstAbilityHandler": None}
                    if evaluation_callers:
                        frames["caller"] = evaluation_caller(waiting)
                        waiting = None
                    samples.append(frames)
                    continue
                if evaluation_callers:
                    if text == WAIT_HEADER:
                        waiting = []
                    elif waiting is not None:
                        match = WAIT_FRAME.fullmatch(text)
                        if match and len(waiting) < MAX_WAIT_FRAMES:
                            waiting.append(match[1])
                        else:
                            waiting = None
                if frames is not None:
                    # AiController prints up to 30 frames. A kill can truncate the sample.
                    if (frames["frames"] == 30 or not line.startswith(b"\tat ")
                            or not line.rstrip(b"\r\n").endswith(b")")):
                        frames = None
                        continue
                    frames["frames"] += 1
                    if frames["firstAbilityHandler"] is None and (match := ABILITY_FRAME.match(line)):
                        frames["firstAbilityHandler"] = match[1].decode("ascii")
    except FileNotFoundError:
        return None, None
    return failures, samples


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


def summarize(plan, runs, *, evaluation_timeouts=False, evaluation_callers=False):
    evaluation_timeouts = evaluation_timeouts or evaluation_callers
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
        failures = samples = None
        if attempt:
            failures, samples = log_diagnostics(work / "child.log", evaluation_timeouts,
                                                evaluation_callers=evaluation_callers)
        rows.append({"id": key, "arm": slot["arm"], "status": status,
                     "searchSeats": completed_search(work, slot, config, attempt) if status == "NORMAL" else None,
                     "unverifiedFailureLines": failures})
        if evaluation_timeouts:
            rows[-1]["unverifiedEvaluationTimeouts"] = samples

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
        if evaluation_timeouts:
            sampled = [g for g in games if g["unverifiedEvaluationTimeouts"]]
            arms[arm]["gamesWithEvaluationTimeoutsByStatus"] = dict(Counter(g["status"] for g in sampled))
            arms[arm]["evaluationTimeoutMarkers"] = sum(len(g["unverifiedEvaluationTimeouts"]) for g in sampled)
            if evaluation_callers:
                arms[arm]["evaluationTimeoutMarkersByCaller"] = dict(Counter(
                    sample["caller"] for g in sampled for sample in g["unverifiedEvaluationTimeouts"]))
    version = "COMMANDER_SEARCH_REPORT_V2" if evaluation_timeouts else "COMMANDER_SEARCH_REPORT_V1"
    caveat = "Unverified messages capped at five per JVM. Neither messages nor returned reasons count all exceptions."
    if evaluation_timeouts:
        caveat = ("Picker messages are capped at five per JVM. Worker samples are separate, unverified and possibly "
                  "incomplete. Neither measure determines game status or timeout cause.")
    if evaluation_callers:
        version = "COMMANDER_SEARCH_REPORT_V3"
        caveat += " Caller labels describe adjacent wait stacks only and do not identify the player."
    return {"version": version, "planDigest": schedule["planDigest"],
            "partition": plan["partition"], "condition": plan["condition"],
            "logCaveat": caveat,
            "arms": arms, "games": rows}


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("plan", type=Path)
    parser.add_argument("runs", type=Path)
    parser.add_argument("--evaluation-timeouts", action="store_true",
                        help="include unverified AI worker stack samples in the V2 report")
    parser.add_argument("--evaluation-callers", action="store_true",
                        help="include worker samples and unverified waiting paths in the V3 report")
    args = parser.parse_args()
    try:
        result = summarize(load_json(args.plan), args.runs, evaluation_timeouts=args.evaluation_timeouts,
                           evaluation_callers=args.evaluation_callers)
        print(json.dumps(result, indent=2, allow_nan=False))
    except (KeyError, TypeError, ValueError, OSError, OverflowError) as error:
        parser.exit(2, f"{error}\n")
