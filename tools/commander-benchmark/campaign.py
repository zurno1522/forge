"""Run or resume a serial Linux development schedule, pausing between games."""
import argparse
import json
import math
import os
from pathlib import Path
import signal
import subprocess
import sys
import time
import traceback

from report import analyze, parent_attempts
from run_slot import check_attempt, checked_config, recover_failure, recover_locked, run_assigned, write_once
from runtime_inputs import file_hash, snapshot_classpath
from schedule import build_schedule, digest, load_json
from service_scope import exclusive_root, identify_service


def manifest(plan_id, alpha, managed):
    sources = ("campaign", "run_slot", "process_boundary", "runtime_inputs", "service_scope",
               "schedule", "report", "resource_report")
    return {"version": "COMMANDER_DEV_CAMPAIGN_V1", "planDigest": plan_id,
            "supervision": "SYSTEMD_USER" if managed else "LOCAL",
            "analysis": "COMMANDER_ANALYSIS_V1", "alpha": alpha, "minimumGain": None,
            "stoppingRule": "FIXED_SCHEDULE_NO_RETRIES",
            "sources": {name: file_hash(Path(__file__).with_name(name + ".py")) for name in sources}}


def check_idle(root):
    if os.path.lexists(root / "active"):
        raise ValueError("active attempt requires verified cleanup before admission")
    active_slots = root / "active-slots"
    if active_slots.is_dir() and any(active_slots.iterdir()):
        raise ValueError("active parallel attempt requires verified cleanup before admission")


def checksum_name(key):
    # V1 slot ids contain two decimal indices and a fixed arm name.
    return key.replace("/", "-") + ".json"


def checksum_value(base, slot, receipt, managed):
    if not managed:
        return digest(receipt)
    # A different service invocation may own each session. Bind the original
    # scope and command alongside the result for later verification.
    work = base / slot["id"]
    return {"receipt": digest(receipt), "assignment": file_hash(work / "assignment.json")}


def publish_checksum(base, slot, receipt, managed):
    # A killed writer may leave its temporary file on either side of link().
    # Keep scratch files with the attempt, outside the strict receipt inventory.
    path = base.parent / "receipts" / checksum_name(slot["id"])
    write_once(path, checksum_value(base, slot, receipt, managed), staging=base / slot["id"])


def verified_attempt(base, config, slot, receipt, managed):
    work = base / slot["id"]
    scope = load_json(work / "assignment.json")["serviceScope"] if managed else None
    if managed and receipt["result"]["status"] == "SUPERVISOR_FAILURE":
        # Recovery already validated the assignment and proved cleanup when
        # publishing its checksum. Recheck the surviving first-turn evidence.
        result = recover_failure(work, base.name, slot, config, receipt)["result"]
    else:
        result = check_attempt(base, config, slot, receipt, scope)
    checksum = base.parent / "receipts" / checksum_name(slot["id"])
    if load_json(checksum) != checksum_value(base, slot, receipt, managed):
        raise ValueError(f"changed campaign receipt for {slot['id']}")
    return result


def open_campaign(root, plan, config, schedule, alpha, *, managed=False):
    if not managed:
        check_idle(root)
    checked_config(plan, config)
    base = root / schedule["planDigest"]
    path = root / "campaign.json"
    frozen = manifest(base.name, alpha, managed)
    if path.exists():
        if digest(load_json(path)) != digest(frozen):
            raise ValueError("campaign plan, supervision, analysis or runner changed")
    else:
        if any(root.iterdir()):
            raise ValueError("new campaign requires an empty root")
        base.mkdir()
        (root / "receipts").mkdir()
        # Freeze before the first service marker, even if killed during staging.
        write_once(base / "plan.json", plan)
        write_once(base / "config.json", config)
        write_once(path, frozen)
    for filename, value in (("plan.json", plan), ("config.json", config)):
        if digest(load_json(base / filename)) != digest(value):
            raise ValueError(f"frozen {filename} differs")
    attempts = parent_attempts(schedule, root)
    slots = schedule["slots"]
    checksums = root / "receipts"
    inventory = {p.name for p in checksums.iterdir()}
    active = None
    if managed and os.path.lexists(root / "active"):
        marker = load_json(root / "active")
        key = marker["slot"]
        published = attempts.pop(key, None)
        if len(attempts) >= len(slots) or slots[len(attempts)]["id"] != key:
            raise ValueError("interrupted slot is out of launch order")
        active = slots[len(attempts)]
        if checksum_name(key) in inventory:
            if published is None:
                raise ValueError("interrupted slot lost its published receipt")
            verified_attempt(base, config, active, published, True)
            inventory.remove(checksum_name(key))
    if set(attempts) != {s["id"] for s in slots[:len(attempts)]}:
        raise ValueError("receipts do not follow the original launch order")
    for slot in slots[len(attempts) + int(active is not None):]:
        if os.path.lexists(base / slot["id"]):
            raise ValueError(f"reserved slot without receipt: {slot['id']}")
    if inventory != {checksum_name(key) for key in attempts}:
        raise ValueError("campaign receipt inventory differs from published attempts")
    results = [verified_attempt(base, config, slot, attempts[slot["id"]], managed)
               for slot in slots[:len(attempts)]]
    if active is not None:
        checksum = checksums / checksum_name(active["id"])

        def finish_recovery(receipt):
            if not checksum.exists():
                publish_checksum(base, active, receipt, True)
            results.append(verified_attempt(base, config, active, receipt, True))

        recover_locked(plan, active, root, before_release=finish_recovery)
        print(json.dumps({"recovered": results[-1]}), flush=True)
    return results


def spawn_worker(root, plan, config, plan_id, slot, scope=None, *, active_path=None):
    # A fresh process isolates child CPU/RSS accounting and subreaper ownership.
    # In a managed session the fork and game inherit the controller's cgroup.
    base = root / plan_id

    def remember(evidence):
        publish_checksum(base, slot, evidence, scope is not None)

    pid = os.fork()
    if pid == 0:
        try:
            if scope is not None:
                # A service stop must terminate the fork with the rest of the
                # cgroup. Only signals to the controller request a clean pause.
                signal.signal(signal.SIGTERM, signal.SIG_DFL)
            elif active_path is not None:
                # In parallel local mode the parent coordinates clean drain on SIGINT/SIGTERM.
                signal.signal(signal.SIGINT, signal.SIG_IGN)
                signal.signal(signal.SIGTERM, signal.SIG_IGN)
            run_assigned(plan, config, plan_id, slot, root, scope, time.monotonic(),
                         before_release=remember, active_path=active_path)
        except BaseException:
            traceback.print_exc()
            os._exit(2)
        os._exit(0)
    return pid


def supervise_one(root, plan, config, plan_id, slot, scope=None):
    base = root / plan_id
    pid = spawn_worker(root, plan, config, plan_id, slot, scope)
    _, status = os.waitpid(pid, 0)
    if status != 0:
        raise RuntimeError(f"supervisor failed for {slot['id']}, inspect the campaign before resuming")
    check_idle(root)
    receipt = load_json(base / slot["id"] / "attempt.json")
    return verified_attempt(base, config, slot, receipt, scope is not None)


def run_parallel(root, plan, config, plan_id, slots, prior, workers, args, start, should_pause):
    """Run up to `workers` isolated slot supervisors concurrently, always draining cleanly on stop."""
    base = root / plan_id
    snapshot_classpath(config["classPath"], base / "runtime")
    active_dir = root / "active-slots"
    active_dir.mkdir(exist_ok=True)
    in_flight = {}
    completed = {}
    next_index = prior
    stop_reason = None
    worker_error = None
    inspect_failure = False

    while in_flight or (stop_reason is None and next_index < len(slots)):
        while stop_reason is None and len(in_flight) < workers and next_index < len(slots):
            if should_pause():
                stop_reason = "PAUSE_REQUESTED"
                break
            if args.minutes is not None and time.monotonic() - start >= args.minutes * 60:
                stop_reason = "TIME_LIMIT"
                break
            if args.max_games is not None and next_index - prior >= args.max_games:
                stop_reason = "GAME_LIMIT"
                break
            slot = slots[next_index]
            active_file = active_dir / checksum_name(slot["id"])
            pid = spawn_worker(root, plan, config, plan_id, slot, active_path=active_file)
            in_flight[pid] = (next_index, slot, active_file)
            next_index += 1
        if not in_flight:
            break
        try:
            pid, status = os.waitpid(-1, 0)
        except InterruptedError:
            if should_pause() and stop_reason is None:
                stop_reason = "PAUSE_REQUESTED"
            continue
        if pid not in in_flight:
            continue
        idx, slot, active_file = in_flight.pop(pid)
        if status != 0:
            if worker_error is None:
                worker_error = f"supervisor failed for {slot['id']}, inspect the campaign before resuming"
            stop_reason = "WORKER_ERROR"
            continue
        if os.path.lexists(active_file):
            if worker_error is None:
                worker_error = f"active marker remained for {slot['id']}, inspect the campaign before resuming"
            stop_reason = "WORKER_ERROR"
            continue
        receipt = load_json(base / slot["id"] / "attempt.json")
        result = verified_attempt(base, config, slot, receipt, False)
        completed[idx] = result
        print(json.dumps(result), flush=True)
        if result["status"] in ("CHILD_FAILURE", "INVALID_EVIDENCE"):
            inspect_failure = True
            stop_reason = "INSPECT_FAILURE"

    if worker_error is not None:
        raise RuntimeError(worker_error)
    check_idle(root)
    ordered = [completed[i] for i in range(prior, next_index)]
    reason = "INSPECT_FAILURE" if inspect_failure else (stop_reason or "SCHEDULE_EXHAUSTED")
    return ordered, reason


def run(args):
    if sys.platform != "linux" or len(list(Path("/proc/self/task").iterdir())) != 1:
        raise ValueError("campaign requires a single-threaded Linux controller")
    workers = getattr(args, "workers", 1)
    if (not 0 < args.alpha < 1 or (args.max_games is not None and args.max_games <= 0)
            or (args.minutes is not None and (args.minutes <= 0 or not math.isfinite(args.minutes * 60)))
            or type(workers) is not int or workers < 1):
        raise ValueError("expected 0 < alpha < 1, workers >= 1 and positive finite session limits")
    if workers > 1 and args.service_unit is not None:
        raise ValueError("parallel workers are supported in local mode only; omit --service-unit")
    pause = False

    def request_pause(*_):
        nonlocal pause
        pause = True

    # A signal to the controller requests a pause between games.
    signal.signal(signal.SIGINT, request_pause)
    signal.signal(signal.SIGTERM, request_pause)
    start = time.monotonic()
    plan, config = load_json(args.plan), load_json(args.config)
    schedule = build_schedule(plan)
    slots = schedule["slots"]
    root = args.runs.resolve()
    root.mkdir(parents=True, exist_ok=True)
    with exclusive_root(root):
        scope = identify_service(args.service_unit) if args.service_unit is not None else None
        results = open_campaign(root, plan, config, schedule, args.alpha, managed=scope is not None)
        prior = len(results)
        if workers == 1:
            reason = "SCHEDULE_EXHAUSTED"
            for slot in slots[prior:]:
                check_idle(root)
                if pause or (args.minutes is not None and time.monotonic() - start >= args.minutes * 60):
                    reason = "PAUSE_REQUESTED" if pause else "TIME_LIMIT"
                    break
                if args.max_games is not None and len(results) - prior >= args.max_games:
                    reason = "GAME_LIMIT"
                    break
                result = supervise_one(root, plan, config, schedule["planDigest"], slot, scope)
                results.append(result)
                print(json.dumps(result), flush=True)
                if result["status"] in ("CHILD_FAILURE", "INVALID_EVIDENCE"):
                    reason = "INSPECT_FAILURE"
                    break
        else:
            new_results, reason = run_parallel(root, plan, config, schedule["planDigest"], slots,
                                               prior, workers, args, start, lambda: pause)
            results.extend(new_results)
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
    parser.add_argument("--service-unit", help="run as the main process of a dedicated systemd user service")
    parser.add_argument("--max-games", type=int)
    parser.add_argument("--minutes", type=float)
    parser.add_argument("--workers", type=int, default=1, help="concurrent local slot supervisors (default 1)")
    args = parser.parse_args()
    try:
        return run(args)
    except (KeyError, TypeError, ValueError, OSError, RuntimeError, subprocess.SubprocessError) as error:
        parser.exit(2, f"{error}\n")


if __name__ == "__main__":
    sys.exit(main())
