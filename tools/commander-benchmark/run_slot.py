"""Run one predeclared development slot and persist its parent disposition."""
import argparse
import json
import math
import os
from pathlib import Path
import re
import subprocess
import sys
import tempfile
import time

from service_scope import exclusive_root, identify_service, verify_empty
from runtime_inputs import file_hash, snapshot_classpath, verify_inputs
from process_boundary import supervise
from report import classify, valid_seat
from schedule import build_schedule, digest, load_json, unique_fields


def write_once(path, value):
    # A reader sees a complete document. The final link can never replace a prior receipt.
    with tempfile.NamedTemporaryFile(mode="w", encoding="utf-8", dir=path.parent, delete=False) as stream:
        temporary = Path(stream.name)
        try:
            json.dump(value, stream, allow_nan=False)
            stream.write("\n")
            stream.flush()
            os.fsync(stream.fileno())
            os.link(temporary, path)
        finally:
            temporary.unlink()


def check_activity(rows, slot):
    if not isinstance(rows, list) or len(rows) != 4:
        raise ValueError("missing participant search evidence")
    seen = set()
    for row in rows:
        seat = row["seat"]
        if not valid_seat(seat) or seat in seen:
            raise ValueError("invalid search participant")
        seen.add(seat)
        facts = row["search"]
        started, returned, rollouts, decided = (facts[k] for k in
                                                ("started", "returned", "rollouts", "decidedByRollouts"))
        reasons = facts["returnedReasons"]
        if (not isinstance(reasons, dict) or
                any(type(n) is not int or n < 0 for n in (started, returned, rollouts, decided, *reasons.values()))
                or not decided <= returned <= started or decided > rollouts or sum(reasons.values()) != returned
                or (rollouts and not returned) or (slot["policies"][seat - 1] == "H" and started)):
            raise ValueError("inconsistent per-participant search evidence")


def verify_assignment(assigned, plan_digest, slot, properties_digest, deck_files=None):
    if (assigned["version"] not in ("COMMANDER_CHILD_V1", "COMMANDER_CHILD_V2", "COMMANDER_CHILD_V3")
            or assigned["kind"] != "ASSIGNED" or assigned["planDigest"] != plan_digest
            or assigned["id"] != slot["id"] or type(assigned["seed"]) is not int
            or assigned["seed"] != slot["seed"]):
        raise ValueError("child identity does not match the scheduled slot")
    seats = set()
    for participant in assigned["participants"]:
        seat = participant["seat"]
        if not valid_seat(seat) or seat in seats:
            raise ValueError("invalid registration")
        seats.add(seat)
        deck_id = slot["seats"][seat - 1]
        if deck_files is not None and "printingsDigest" in deck_files[deck_id]:
            expected = deck_files[deck_id]["printingsDigest"]
            actual = participant.get("resolvedPrintings")
            if assigned["version"] != "COMMANDER_CHILD_V3" or not actual or digest(actual) != expected:
                raise ValueError(f"registered printings differ from inspection at seat {seat}")
        if (digest(participant["deck"]) != deck_id
                or participant["mcEnabled"] is not (slot["policies"][seat - 1] == "M")
                or participant["maxOverride"] is not False or participant["attackOverride"] is not False
                or participant["startingLife"] != 40 or participant["profile"] != "Default"
                or digest(participant["properties"]) != properties_digest):
            raise ValueError("registered deck, policy or rules differ from assignment")
    if len(seats) != 4:
        raise ValueError("expected four registered participants")


def first_turn(row):
    if row["kind"] != "FIRST_TURN" or not valid_seat(row["startingSeat"]):
        raise ValueError("invalid first-turn receipt")
    return row["startingSeat"]


def interrupted_start(path, plan_digest, slot, properties_digest, deck_files=None):
    # A kill may truncate the next UTF-8 record. Decode only complete prefix lines.
    with path.open("rb") as stream:
        header, start = stream.readline(), stream.readline()
    if not header.endswith(b"\n") or not start.endswith(b"\n"):
        return None
    assigned = json.loads(header, object_pairs_hook=unique_fields)
    verify_assignment(assigned, plan_digest, slot, properties_digest, deck_files)
    if assigned["version"] == "COMMANDER_CHILD_V1":
        return None
    row = json.loads(start, object_pairs_hook=unique_fields)
    return None if row["kind"] == "OUTCOME" else first_turn(row)


def verified_result(path, plan_digest, slot, properties_digest, deck_files=None, *, process=None):
    with path.open("rb") as stream:
        rows = []
        for line in stream:
            if len(rows) == 3 or not line.endswith(b"\n"):
                raise ValueError("unexpected trailing or partial child record")
            rows.append(json.loads(line, object_pairs_hook=unique_fields))
    if len(rows) < 2 or rows[-1]["kind"] != "OUTCOME":
        raise ValueError("incomplete child outcome")
    assigned, terminal = rows[0], rows[-1]
    verify_assignment(assigned, plan_digest, slot, properties_digest, deck_files)
    if assigned["version"] != "COMMANDER_CHILD_V1":
        observed = first_turn(rows[1]) if len(rows) == 3 else None
        if terminal["startingSeat"] != observed:
            raise ValueError("terminal starting seat contradicts first-turn evidence")
    elif len(rows) != 2:
        raise ValueError("unexpected V1 child record")
    check_activity(terminal["activity"], slot)
    result = {"id": slot["id"], "status": "NORMAL", "startingSeat": terminal["startingSeat"],
              "winnerSeat": terminal["winnerSeat"], "outcome": terminal["outcome"]}
    classify(result, slot["focalSeat"])
    if process is not None and "nativeMatchNanos" in terminal:
        # Optional timing is checked by the resource report independently of scoring.
        process["nativeMatchNanos"] = terminal["nativeMatchNanos"]
    return result


def checked_config(plan, config):
    if (plan["partition"] != "development"
            or config.get("version") not in ("COMMANDER_DEV_EXECUTION_V1", "COMMANDER_DEV_EXECUTION_V2")
            or digest(config) != plan["executionConfigDigest"]):
        raise ValueError("expected development plan and matching frozen execution config")
    prefix = config["javaCommand"]
    if not isinstance(prefix, list) or not prefix or not all(isinstance(s, str) and s for s in prefix):
        raise ValueError("javaCommand must be an argument array for the direct JVM")
    if any(arg in ("-cp", "-classpath", "--class-path", "-jar") for arg in prefix):
        raise ValueError("supply the frozen classPath separately from javaCommand")
    jars = config["classPath"]
    if not isinstance(jars, list) or not jars:
        raise ValueError("expected an ordered, nonempty list of runtime JARs")
    for jar in jars:
        path = Path(jar["path"])
        if not path.is_absolute() or path.suffix != ".jar" or not re.fullmatch("[a-f0-9]{64}", jar["sha256"]):
            raise ValueError("classPath requires absolute JAR paths and digests")
    if not re.fullmatch("[a-f0-9]{64}", config["propertiesDigest"]):
        raise ValueError("expected digest of resolved Default properties")
    for key in ("wallSeconds", "gameSeconds", "cleanupSeconds"):
        n = config[key]
        if type(n) not in (int, float) or not math.isfinite(n) or n <= 0:
            raise ValueError(f"invalid {key}")
    deck_files = config["deckFiles"]
    if set(deck_files) != set(plan["decks"]):
        raise ValueError("config must supply exactly the four planned decks")
    for entry in deck_files.values():
        if config["version"] == "COMMANDER_DEV_EXECUTION_V2":
            if not re.fullmatch("[a-f0-9]{64}", entry.get("printingsDigest", "")):
                raise ValueError("missing or invalid inspected printing digest")
        elif "printingsDigest" in entry:
            raise ValueError("printing verification requires COMMANDER_DEV_EXECUTION_V2")
    if any(entry.get("kind", "FILE") != "FILE" for entry in deck_files.values()):
        raise ValueError("expected individual deck files")
    verify_inputs(deck_files.values())
    verify_inputs(config["buildFiles"])


def run_slot(plan, config, key, root, service_unit=None):
    runs = root.resolve()
    runs.mkdir(parents=True, exist_ok=True)
    with exclusive_root(runs):
        if (runs / "campaign.json").exists():
            raise ValueError("campaign root requires campaign.py")
        scope = identify_service(service_unit) if service_unit else None
        return run_locked(plan, config, key, runs, scope)


def run_locked(plan, config, key, runs, scope):
    preparation_start = time.monotonic()
    schedule = build_schedule(plan)
    slots = {s["id"]: s for s in schedule["slots"]}
    if key not in slots:
        raise ValueError("unknown slot")
    return run_assigned(plan, config, schedule["planDigest"], slots[key], runs, scope, preparation_start)


def slot_command(config, plan_id, slot, child_file, classpath):
    mc_seat = next((i for i, policy in enumerate(slot["policies"], 1) if policy == "M"), 0)
    return [*config["javaCommand"], "-cp", classpath, "forge.view.CommanderBenchmarkChild",
            str(child_file), plan_id, slot["id"], str(slot["seed"]), str(mc_seat),
            *(config["deckFiles"][d]["path"] for d in slot["seats"])]


def run_assigned(plan, config, plan_id, slot, runs, scope, preparation_start):
    """Run a materialized assignment with exclusive admission in a fresh supervisor."""
    key = slot["id"]
    checked_config(plan, config)
    root = runs / plan_id
    root.mkdir(parents=True, exist_ok=True)
    work = root / key
    child_file = work / "child.jsonl"
    result = {"id": key, "status": "SUPERVISOR_FAILURE", "outcome": None, "winnerSeat": None, "startingSeat": None}
    evidence = {"version": "COMMANDER_ATTEMPT_V1", "planDigest": plan_id, "result": result}
    # Serialize all plans sharing this run directory. An interrupted parent
    # leaves its identity here until recovery has established cleanup.
    active = runs / "active"
    if scope is not None:
        if work.exists():
            raise FileExistsError(f"slot already reserved: {work}")
        write_once(active, {"version": "COMMANDER_SERVICE_MARKER_V1", "planDigest": plan_id,
                            "slot": key, "serviceScope": scope})
    else:
        with active.open("x", encoding="utf-8") as marker:
            marker.write(f"{plan_id}/{key}\n")
            marker.flush()
            os.fsync(marker.fileno())
    try:
        for filename, value in (("plan.json", plan), ("config.json", config)):
            frozen = root / filename
            if not frozen.exists():
                write_once(frozen, value)
            elif load_json(frozen) != value:
                raise ValueError(f"frozen {filename} differs")
        classpath = snapshot_classpath(config["classPath"], root / "runtime")
        command = slot_command(config, plan_id, slot, child_file, classpath)
        work.mkdir(parents=True, exist_ok=False)
        assignment = {"slot": slot, "planDigest": plan_id, "command": command}
        if scope is not None:
            assignment["serviceScope"] = scope
        write_once(work / "assignment.json", assignment)
    except BaseException:
        if scope is None:
            active.unlink()
        raise

    registration = (plan_id, slot, config["propertiesDigest"], config["deckFiles"])

    def validate_registration():
        try:
            with child_file.open("rb") as stream:
                header = stream.readline()
                if not header.endswith(b"\n") or stream.read(1):
                    raise ValueError("expected only a complete assignment before gameplay")
            verify_assignment(json.loads(header, object_pairs_hook=unique_fields), *registration)
        except (KeyError, TypeError, ValueError, OSError) as failure:
            evidence["error"] = str(failure)
            return False
        return True

    ready_check = validate_registration if config["version"] == "COMMANDER_DEV_EXECUTION_V2" else None
    try:
        with (work / "child.log").open("xb") as log:
            preparation = time.monotonic() - preparation_start
            process = supervise(command, config["wallSeconds"], config["cleanupSeconds"], cwd=config["workingDirectory"],
                                handshake=(work / "ready", work / "go", config["gameSeconds"]), log=log,
                                validate_ready=ready_check)
        process["slotPreparationSeconds"] = preparation
        evidence["process"] = process
        if process["exitCode"] == 86:
            result["status"] = "EVALUATION_ABANDONED"
        elif process["gameTimeout"] or process["wallTimeout"]:
            result["status"] = "TIMEOUT"
        elif "error" in evidence:
            result["status"] = "INVALID_EVIDENCE"
        elif process["exitCode"] != 0:
            result["status"] = "CHILD_FAILURE"
        else:
            try:
                if process["launchToGameSeconds"] is None:
                    raise ValueError("child never received gameplay release")
                checked_config(plan, config)
                for jar in config["classPath"]:
                    if file_hash(root / "runtime" / (jar["sha256"] + ".jar")) != jar["sha256"]:
                        raise ValueError("staged runtime changed during play")
                evidence["result"] = verified_result(child_file, *registration, process=process)
            except (KeyError, TypeError, ValueError, OSError) as failure:
                result["status"] = "INVALID_EVIDENCE"
                evidence["error"] = str(failure)
        if result["status"] in ("TIMEOUT", "CHILD_FAILURE", "EVALUATION_ABANDONED") and process["launchToGameSeconds"] is not None:
            try:
                result["startingSeat"] = interrupted_start(child_file, *registration)
            except (KeyError, TypeError, ValueError, OSError) as failure:
                evidence["startEvidenceError"] = str(failure)
    except Exception as failure:
        evidence["error"] = str(failure)
        write_once(work / "attempt.json", evidence)
        raise
    if child_file.is_file():
        evidence["childSha256"] = file_hash(child_file)
    write_once(work / "attempt.json", evidence)
    active.unlink()
    return evidence


def recover_slot(plan, key, root):
    schedule = build_schedule(plan)
    slot = next((s for s in schedule["slots"] if s["id"] == key), None)
    if slot is None:
        raise ValueError("unknown slot")
    plan_id = schedule["planDigest"]
    with exclusive_root(root):
        active = root / "active"
        marker = load_json(active)
        if (marker["version"] != "COMMANDER_SERVICE_MARKER_V1" or marker["planDigest"] != plan_id
                or marker["slot"] != key):
            raise ValueError("active marker belongs to a different attempt")
        scope = marker["serviceScope"]
        verify_empty(scope)
        work = root / plan_id / key
        work.mkdir(parents=True, exist_ok=True)
        assignment_path = work / "assignment.json"
        if assignment_path.exists():
            assignment = load_json(assignment_path)
            if (assignment["planDigest"] != plan_id or assignment["slot"] != slot
                    or assignment.get("serviceScope") != scope):
                raise ValueError("service assignment differs from interrupted slot")
        else:
            write_once(assignment_path, {"slot": slot, "planDigest": plan_id, "serviceScope": scope,
                                         "command": None})
        receipt = work / "attempt.json"
        if receipt.exists():
            evidence = load_json(receipt)
            if (evidence["version"] != "COMMANDER_ATTEMPT_V1" or evidence["planDigest"] != plan_id
                    or evidence["result"]["id"] != key):
                raise ValueError("existing receipt identity differs from the interrupted slot")
            classify(evidence["result"], slot["focalSeat"])
        else:
            result = {"id": key, "status": "SUPERVISOR_FAILURE", "outcome": None,
                      "winnerSeat": None, "startingSeat": None}
            evidence = {"version": "COMMANDER_ATTEMPT_V1", "planDigest": plan_id, "result": result,
                        "error": "interrupted supervisor; service subtree verified empty"}
            child = work / "child.jsonl"
            if child.is_file():
                evidence["childSha256"] = file_hash(child)
                try:
                    config = load_json(root / plan_id / "config.json")
                    if digest(config) != plan["executionConfigDigest"]:
                        raise ValueError("frozen config digest differs")
                    if (work / "go").is_file():
                        result["startingSeat"] = interrupted_start(
                            child, plan_id, slot, config["propertiesDigest"], config["deckFiles"])
                except (OSError, KeyError, TypeError, ValueError) as error:
                    evidence["startEvidenceError"] = str(error)
            write_once(receipt, evidence)
        active.unlink()
        return evidence


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("plan", type=Path)
    parser.add_argument("config", type=Path)
    parser.add_argument("slot")
    parser.add_argument("root", type=Path)
    mode = parser.add_mutually_exclusive_group()
    mode.add_argument("--service-unit", help="record the containing systemd user service for recovery")
    mode.add_argument("--recover", action="store_true", help="resolve an interrupted service-bound slot")
    args = parser.parse_args()
    try:
        plan = load_json(args.plan)
        if args.recover:
            evidence = recover_slot(plan, args.slot, args.root)
        else:
            evidence = run_slot(plan, load_json(args.config), args.slot, args.root, args.service_unit)
        print(json.dumps(evidence))
        if evidence["result"]["status"] != "NORMAL":
            sys.exit(1)
    except (OSError, KeyError, ValueError, TypeError, RuntimeError, subprocess.SubprocessError) as error:
        parser.exit(2, f"attempt failed: {error}\n")


if __name__ == "__main__":
    main()
