"""Prepare guarded development replays from a frozen Doctor operations config. No games."""
import argparse
from copy import deepcopy
import json
import os
from pathlib import Path
import subprocess

from prepare_first_run import file_entry
from run_slot import checked_config
from runtime_inputs import verify_inputs
from schedule import build_schedule, digest, load_json
from split_review import LINEUP, check_lineup

BUDGET = "FLAT_MC_DECISION_BUDGET_MS"
TURN = "FLAT_MC_TURN_BUDGET_MS"
OPTION = "-Dforge.benchmark.decisionMs"
TURN_OPTION = "-Dforge.benchmark.turnMs"
TURN_LEVELS = ("2000", "3000", "4000", "5000")


DECISION_TRIAL = (("450", None), ("750", None))
TURN_TRIAL = tuple(("750", turn) for turn in TURN_LEVELS)
BASE_AT_FOUR = (("750", "4000"), ("1500", "4000"))


def validate_trial(millis, turn):
    if (millis, turn) not in DECISION_TRIAL + TURN_TRIAL + BASE_AT_FOUR:
        raise ValueError("unexpected budget combination")


def frozen_trial(command):
    def value(key):
        args = [s for s in command if s == key or s.startswith(key + "=")]
        if len(args) > 1:
            raise ValueError("duplicate trial option")
        return args[0].partition("=")[2] if args else None

    millis, turn = value(OPTION), value(TURN_OPTION)
    if millis is not None or turn is not None:
        validate_trial(millis, turn)
        if value("-Dforge.benchmark.turnClock") != "operations":
            raise ValueError("budget trial requires operations")
    return millis, turn


def home_argument(command):
    homes = [s for s in command if s == "-Duser.home" or s.startswith("-Duser.home=")]
    if len(homes) != 1 or not homes[0].partition("=")[2]:
        raise ValueError("expected one isolated home")
    return homes[0]


def trial_command(command, root, millis, turn=None):
    validate_trial(millis, turn)
    if [s for s in command if s.startswith("-Dforge.benchmark.turnClock")] != [
            "-Dforge.benchmark.turnClock=operations"] or any(s.startswith((OPTION, TURN_OPTION)) for s in command):
        raise ValueError("expected the original operations command")
    home = home_argument(command)
    options = [f"{OPTION}={millis}"]
    if turn is not None:
        options.append(f"{TURN_OPTION}={turn}")
    return [s for s in command if s != home] + options + [f"-Duser.home={root / 'home'}"]


def trial_digest(before, after, original_digest, millis, turn=None):
    validate_trial(millis, turn)
    expected = deepcopy(before)
    seats = expected["participants"]
    if len(seats) != 4 or {seat["seat"] for seat in seats} != {1, 2, 3, 4}:
        raise ValueError("expected four inspected seats")
    for seat in seats:
        props = seat["properties"]
        if digest(props) != original_digest or props[BUDGET] != "450" or props[TURN] != "2000":
            raise ValueError("unexpected baseline profile")
        props[BUDGET] = millis
        props[TURN] = turn or "2000"
    if after != expected:
        raise ValueError("inspection changed outside the requested budget")
    return digest(seats[0]["properties"])


def prepare(plan, config, destination, *, turns=False, base_at_four=False):
    if turns and base_at_four:
        raise ValueError("choose one budget experiment")
    checked_config(plan, config)
    verify_inputs(config["classPath"])
    if (check_lineup(config, load_json(LINEUP)) != plan["decks"]
            or (config["gameSeconds"], config["wallSeconds"]) != (180, 240)):
        raise ValueError("expected the development lineup and 180/240 s limits")
    old, = [x for x in config["buildFiles"] if Path(x["path"]).name == "inspection.json"]
    before = load_json(Path(old["path"]))
    cp = os.pathsep.join(x["path"] for x in config["classPath"])
    decks = [config["deckFiles"][key]["path"] for key in plan["decks"]]
    slots = build_schedule(plan)["slots"]
    destination.mkdir()
    prepared = []
    treatments = BASE_AT_FOUR if base_at_four else TURN_TRIAL if turns else DECISION_TRIAL
    for millis, turn in treatments:
        root = destination / (turn if turns else millis)
        root.mkdir()
        command = trial_command(config["javaCommand"], root, millis, turn)
        path = root / "inspection.json"
        with (root / "inspection.log").open("x") as log:
            subprocess.run([*command[:-1], f"-Duser.home={root / 'inspection-home'}", "-cp", cp,
                            "forge.view.CommanderBenchmarkChild", "--inspect", path, *decks],
                           cwd=config["workingDirectory"], stdout=log, stderr=subprocess.STDOUT,
                           check=True, timeout=180)
        profile = trial_digest(before, load_json(path), config["propertiesDigest"], millis, turn)
        files = [file_entry(path) if x is old else x for x in config["buildFiles"]]
        for launch in ([root / "1", root / "3"] if turn is not None else [root]):
            if turn is not None:
                launch.mkdir()
            arm = dict(config, javaCommand=trial_command(config["javaCommand"], launch, millis, turn),
                       propertiesDigest=profile, buildFiles=files)
            replay = dict(plan, executionConfigDigest=digest(arm))
            if build_schedule(replay)["slots"] != slots:
                raise ValueError("replay changed the schedule")
            checked_config(replay, arm)
            prepared.append((launch, replay, arm))
    verify_inputs(config["classPath"])
    for root, replay, arm in prepared:
        for name, data in (("plan", replay), ("config", arm)):
            (root / f"{name}.json").write_text(json.dumps(data, indent=2) + "\n", encoding="utf-8")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("plan", type=Path)
    parser.add_argument("config", type=Path)
    parser.add_argument("destination", type=Path)
    mode = parser.add_mutually_exclusive_group()
    mode.add_argument("--base-at-four", action="store_true", help="prepare 750 and 1500 ms requests at 4 s")
    mode.add_argument("--turns", action="store_true", help="prepare 2–5 s trials at 750 ms for blocks 1 and 3")
    args = parser.parse_args()
    prepare(load_json(args.plan), load_json(args.config), args.destination.resolve(),
            turns=args.turns, base_at_four=args.base_at_four)
