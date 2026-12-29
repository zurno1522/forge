"""Prepare two guarded development replays from a frozen Doctor operations config. No games."""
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


def home_argument(command):
    homes = [s for s in command if s == "-Duser.home" or s.startswith("-Duser.home=")]
    if len(homes) != 1 or not homes[0].partition("=")[2]:
        raise ValueError("expected one isolated home")
    return homes[0]


def trial_command(command, root, millis):
    if millis not in ("450", "750"):
        raise ValueError("unexpected budget")
    if [s for s in command if s.startswith("-Dforge.benchmark.turnClock")] != [
            "-Dforge.benchmark.turnClock=operations"] or any(s.startswith(OPTION) for s in command):
        raise ValueError("expected the original operations command")
    home = home_argument(command)
    return [s for s in command if s != home] + [f"{OPTION}={millis}", f"-Duser.home={root / 'home'}"]


def trial_digest(before, after, original_digest, millis):
    expected = deepcopy(before)
    seats = expected["participants"]
    if len(seats) != 4 or {seat["seat"] for seat in seats} != {1, 2, 3, 4}:
        raise ValueError("expected four inspected seats")
    for seat in seats:
        props = seat["properties"]
        if digest(props) != original_digest or props[BUDGET] != "450" or props[TURN] != "2000":
            raise ValueError("unexpected baseline profile")
        props[BUDGET] = millis
    if after != expected:
        raise ValueError("inspection changed outside the requested decision budget")
    return digest(seats[0]["properties"])


def prepare(plan, config, destination):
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
    for millis in ("450", "750"):
        root = destination / millis
        root.mkdir()
        command = trial_command(config["javaCommand"], root, millis)
        path = root / "inspection.json"
        with (root / "inspection.log").open("x") as log:
            subprocess.run([*command[:-1], f"-Duser.home={root / 'inspection-home'}", "-cp", cp,
                            "forge.view.CommanderBenchmarkChild", "--inspect", path, *decks],
                           cwd=config["workingDirectory"], stdout=log, stderr=subprocess.STDOUT,
                           check=True, timeout=180)
        profile = trial_digest(before, load_json(path), config["propertiesDigest"], millis)
        files = [file_entry(path) if x is old else x for x in config["buildFiles"]]
        arm = dict(config, javaCommand=command, propertiesDigest=profile, buildFiles=files)
        replay = dict(plan, executionConfigDigest=digest(arm))
        if build_schedule(replay)["slots"] != slots:
            raise ValueError("replay changed the schedule")
        checked_config(replay, arm)
        prepared.append((root, replay, arm))
    verify_inputs(config["classPath"])
    for root, replay, arm in prepared:
        for name, data in (("plan", replay), ("config", arm)):
            (root / f"{name}.json").write_text(json.dumps(data, indent=2) + "\n", encoding="utf-8")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("plan", type=Path)
    parser.add_argument("config", type=Path)
    parser.add_argument("destination", type=Path)
    args = parser.parse_args()
    prepare(load_json(args.plan), load_json(args.config), args.destination.resolve())
