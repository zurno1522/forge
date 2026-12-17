"""Run or resume a serial Linux development schedule, pausing between games."""
import argparse
import json
import math
import os
from pathlib import Path
import signal
import sys
import time
import traceback

from report import analyze, classify, parent_attempts
from resource_report import measurement
from run_slot import checked_config, interrupted_start, run_assigned, slot_command, verified_result, write_once
from runtime_inputs import file_hash
from schedule import build_schedule, digest, load_json
from service_scope import exclusive_root


def manifest(plan_id, alpha):
    sources = ("campaign", "run_slot", "process_boundary", "runtime_inputs", "service_scope",
               "schedule", "report", "resource_report")
    return {"version": "COMMANDER_DEV_CAMPAIGN_V1", "planDigest": plan_id,
            "analysis": "COMMANDER_ANALYSIS_V1", "alpha": alpha, "minimumGain": None,
            "stoppingRule": "FIXED_SCHEDULE_NO_RETRIES",
            "sources": {name: file_hash(Path(__file__).with_name(name + ".py")) for name in sources}}


def check_idle(root):
    if os.path.lexists(root / "active"):
        raise ValueError("active attempt requires verified cleanup before admission")


def check_attempt(base, config, slot, receipt):
    key = slot["id"]
    work = base / key
    raw = work / "child.jsonl"
    staged = [str(base / "runtime" / (jar["sha256"] + ".jar")) for jar in config["classPath"]]
    command = slot_command(config, base.name, slot, raw, os.pathsep.join(staged))
    expected = {"slot": slot, "planDigest": base.name, "command": command}
    if digest(load_json(work / "assignment.json")) != digest(expected):
        raise ValueError(f"changed assignment for {key}")
    result = receipt["result"]
    status = result["status"]
    if (receipt["version"] != "COMMANDER_ATTEMPT_V1" or receipt["planDigest"] != base.name
            or result.keys() != {"id", "status", "outcome", "winnerSeat", "startingSeat"}
            or result["id"] != key or status in ("SUPERVISOR_FAILURE", "UNSTARTED")):
        raise ValueError(f"invalid campaign receipt for {key}")
    classify(result, slot["focalSeat"])
    process = receipt["process"]
    measurement(process, status)
    if (file_hash(raw) if raw.exists() else None) != receipt.get("childSha256"):
        raise ValueError(f"changed child evidence for {key}")
    registration = (raw, base.name, slot, config["propertiesDigest"], config["deckFiles"])
    if status == "NORMAL":
        timings = {}
        if (verified_result(*registration, process=timings) != result
                or timings.get("nativeMatchNanos") != process.get("nativeMatchNanos")):
            raise ValueError(f"outcome differs from child evidence for {key}")
    else:
        start = None
        if status != "INVALID_EVIDENCE" and process["launchToGameSeconds"] is not None:
            try:
                start = interrupted_start(*registration)
            except (KeyError, TypeError, ValueError, OSError):
                if "startEvidenceError" not in receipt:
                    raise
        if start != result["startingSeat"]:
            raise ValueError(f"interrupted start differs for {key}")
    return result


def open_campaign(root, plan, config, schedule, alpha):
    check_idle(root)
    checked_config(plan, config)
    base = root / schedule["planDigest"]
    path = root / "campaign.json"
    frozen = manifest(base.name, alpha)
    if path.exists():
        if digest(load_json(path)) != digest(frozen):
            raise ValueError("campaign plan, analysis or runner changed")
    else:
        if any(root.iterdir()):
            raise ValueError("new campaign requires an empty root")
        base.mkdir()
        write_once(path, frozen)
    attempts = parent_attempts(schedule, root)
    for filename, value in (("plan.json", plan), ("config.json", config)):
        stored = base / filename
        if (attempts or stored.exists()) and digest(load_json(stored)) != digest(value):
            raise ValueError(f"frozen {filename} differs")
    slots = schedule["slots"]
    if set(attempts) != {s["id"] for s in slots[:len(attempts)]}:
        raise ValueError("receipts do not follow the original launch order")
    for slot in slots[len(attempts):]:
        if os.path.lexists(base / slot["id"]):
            raise ValueError(f"reserved slot without receipt: {slot['id']}")
    return [check_attempt(base, config, slot, attempts[slot["id"]]) for slot in slots[:len(attempts)]]


def supervise_one(root, plan, config, plan_id, slot):
    # A fresh process isolates child CPU/RSS accounting and subreaper ownership.
    # Its inherited directory lock also protects the slot if the controller dies.
    pid = os.fork()
    if pid == 0:
        try:
            run_assigned(plan, config, plan_id, slot, root, None, time.monotonic())
        except BaseException:
            traceback.print_exc()
            os._exit(2)
        os._exit(0)
    _, status = os.waitpid(pid, 0)
    if status != 0:
        raise RuntimeError(f"supervisor failed for {slot['id']}, inspect the campaign before resuming")
    check_idle(root)
    base = root / plan_id
    return check_attempt(base, config, slot, load_json(base / slot["id"] / "attempt.json"))


def run(args):
    if sys.platform != "linux" or len(list(Path("/proc/self/task").iterdir())) != 1:
        raise ValueError("campaign requires a single-threaded Linux controller")
    if (not 0 < args.alpha < 1 or (args.max_games is not None and args.max_games <= 0)
            or (args.minutes is not None and (args.minutes <= 0 or not math.isfinite(args.minutes * 60)))):
        raise ValueError("expected 0 < alpha < 1 and positive finite session limits")
    pause = False

    def request_pause(*_):
        nonlocal pause
        pause = True

    # The supervisor inherits these handlers. Only the controller reads the flag.
    signal.signal(signal.SIGINT, request_pause)
    signal.signal(signal.SIGTERM, request_pause)
    start = time.monotonic()
    plan, config = load_json(args.plan), load_json(args.config)
    schedule = build_schedule(plan)
    slots = schedule["slots"]
    root = args.runs.resolve()
    root.mkdir(parents=True, exist_ok=True)
    with exclusive_root(root):
        results = open_campaign(root, plan, config, schedule, args.alpha)
        prior = len(results)
        reason = "SCHEDULE_EXHAUSTED"
        for slot in slots[prior:]:
            check_idle(root)
            if pause or (args.minutes is not None and time.monotonic() - start >= args.minutes * 60):
                reason = "PAUSE_REQUESTED" if pause else "TIME_LIMIT"
                break
            if args.max_games is not None and len(results) - prior >= args.max_games:
                reason = "GAME_LIMIT"
                break
            result = supervise_one(root, plan, config, schedule["planDigest"], slot)
            results.append(result)
            print(json.dumps(result), flush=True)
            if result["status"] in ("CHILD_FAILURE", "INVALID_EVIDENCE"):
                reason = "INSPECT_FAILURE"
                break
        dispositions = {"version": "COMMANDER_DISPOSITIONS_V1", "planDigest": schedule["planDigest"],
                        "attempts": results}
        next_slot = slots[len(results)]["id"] if len(results) < len(slots) else None
        print(json.dumps({"reason": reason, "attempted": len(results), "newAttempts": len(results) - prior,
                          "remaining": len(slots) - len(results), "nextSlot": next_slot,
                          "analysis": analyze(plan, dispositions, args.alpha)}, allow_nan=False))
        return 1 if reason == "INSPECT_FAILURE" else 0


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("plan", type=Path)
    parser.add_argument("config", type=Path)
    parser.add_argument("runs", type=Path)
    parser.add_argument("--alpha", type=float, required=True)
    parser.add_argument("--max-games", type=int)
    parser.add_argument("--minutes", type=float)
    args = parser.parse_args()
    try:
        return run(args)
    except (KeyError, TypeError, ValueError, OSError, RuntimeError) as error:
        parser.exit(2, f"{error}\n")


if __name__ == "__main__":
    sys.exit(main())
