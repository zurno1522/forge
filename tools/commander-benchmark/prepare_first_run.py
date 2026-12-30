"""Prepare the documented local Doctor Who development matchup after the Maven build."""
import argparse
import json
import os
from pathlib import Path
import shutil
import subprocess
import xml.etree.ElementTree as ET

from runtime_inputs import file_hash, tree_hash, verify_inputs
from schedule import build_schedule, digest, load_json
from split_review import LINEUP, LINEUP_DIGEST, check_lineup

TOOLS = Path(__file__).resolve().parent
REPO = TOOLS.parents[1]
DESKTOP = REPO / "forge-gui-desktop"
FIXTURES = REPO / "tools/decision-records/hardening/decks"
PRECONS = REPO / "forge-gui/res/quest/commanderprecons"
DECKS = [FIXTURES / "doctor-who.dck", PRECONS / "Token Triumph [SCD] [2022].dck",
         FIXTURES / "ur-dragon-draconic-domination.dck", PRECONS / "Draconic Destruction [SCD] [2022].dck"]


def file_entry(path):
    return {"path": str(path), "sha256": file_hash(path)}


def rules_inputs(resources):
    # Git desktop builds resolve ../forge-gui/res relative to the desktop module.
    directories = ("cardsfolder", "tokenscripts", "editions", "setlookup", "blockdata", "formats", "ai", "lists")
    return [{"kind": "DIRECTORY_TREE_V1", "path": str(resources / name), "sha256": tree_hash(resources / name)}
            for name in directories]


def build_classpath(work, jar):
    report = DESKTOP / "target/surefire-reports/TEST-forge.view.CommanderPodInspectionTest.xml"
    if not report.is_file():
        raise ValueError("build Forge and run CommanderPodInspectionTest as described in the walkthrough first")
    prop = ET.parse(report).find("./properties/property[@name='java.class.path']")
    if prop is None:
        raise ValueError(f"Maven classpath missing from {report}")
    jars = []
    for entry in prop.get("value").split(os.pathsep):
        if not entry:
            continue
        path = Path(entry)
        if path == DESKTOP / "target/test-classes":
            continue
        if path.is_dir() and path.name == "classes":
            module_jar = work / (path.parent.parent.name + ".jar")
            subprocess.run([jar, "--create", "--file", module_jar, "-C", path, "."], check=True)
            path = module_jar
        if not path.is_absolute() or path.suffix != ".jar":
            raise ValueError(f"unexpected Maven classpath entry {entry}")
        jars.append(path)
    return jars


def pinned_decks(inspection, work):
    if inspection["version"] != "COMMANDER_INSPECTION_V3":
        raise ValueError("rebuild Forge to inspect resolved deck printings")
    participants = sorted(inspection["participants"], key=lambda p: p["seat"])
    checks = sorted(inspection["formatChecks"], key=lambda check: check["seat"])
    for rows in (participants, checks):
        if [row["seat"] for row in rows] != [1, 2, 3, 4]:
            raise ValueError("expected exactly four inspected seats")
    decks = {}
    for participant, check in zip(participants, checks):
        rules = check["rules"]
        if rules["deckConformanceProblem"] or rules["cardsOutsideFormat"]:
            raise ValueError(f"deck failed inspection at seat {check['seat']}: {rules}")
        deck_id = digest(participant["deck"])
        inventory = check["resolvedPrintings"]
        if not inventory or inventory.keys() != participant["deck"].keys():
            raise ValueError(f"incomplete printing inventory at seat {check['seat']}")
        # CardPool can randomize unspecified artwork. Use Forge's own requests
        # with explicit collector numbers when reloading under each game seed.
        path = work / f"seat-{check['seat']}.dck"
        with path.open("x", encoding="utf-8") as stream:
            print("[metadata]", f"Name={deck_id}", sep="\n", file=stream)
            for section, cards in inventory.items():
                print(f"[{section}]", file=stream)
                for card in cards:
                    print(card["count"], card["request"], file=stream)
        decks[deck_id] = {**file_entry(path), "printingsDigest": digest(inventory)}
    return decks


def research_plan(config, lineup, inspection=None, *, no_pruning=False, rollouts=None):
    """Bind the reviewed Doctor schedule to the current build without selecting or launching slots."""
    plan = load_json(LINEUP.parents[1] / "F4-E4-T1/clash-reliability-plan.json")
    checked = config
    if rollouts is not None and (not no_pruning or rollouts not in ("4", "6")):
        raise ValueError("rollouts override requires --no-pruning with 4 or 6")
    if no_pruning:
        if inspection is None:
            raise ValueError("no-pruning plan requires inspected properties")
        seats = inspection.get("participants", [])
        if len(seats) != 4 or {seat.get("seat") for seat in seats} != {1, 2, 3, 4}:
            raise ValueError("expected four inspected seats")
        expected_rollouts = rollouts or "4"
        restored = set()
        for seat in seats:
            props = dict(seat["properties"])
            if digest(props) != config["propertiesDigest"]:
                raise ValueError("inspected properties differ from config digest")
            if props.get("FLAT_MC_PRUNING") != "false" or props.get("FLAT_MC_ROLLOUTS_PER_CANDIDATE") != expected_rollouts:
                raise ValueError("inspected properties do not match requested pruning override")
            props["FLAT_MC_PRUNING"] = "true"
            if rollouts == "6":
                props["FLAT_MC_ROLLOUTS_PER_CANDIDATE"] = "4"
            restored.add(digest(props))
        if len(restored) != 1:
            raise ValueError("expected identical baseline properties at every seat")
        checked = dict(config, propertiesDigest=restored.pop())
    if (plan["partition"] != "development" or plan["condition"] != "H/M"
            or plan["decks"] != check_lineup(checked, lineup)):
        raise ValueError("unexpected research plan or deck order")
    return dict(plan, executionConfigDigest=digest(config))


def prepare(work, *, research=False, matched=False, scans=False, no_pruning=False, rollouts=None):
    if no_pruning and not scans:
        raise ValueError("--no-pruning requires --scans")
    if rollouts is not None and not no_pruning:
        raise ValueError("--rollouts requires --no-pruning")
    matched = matched or scans
    research = research or matched
    java = shutil.which("java")
    if java is None:
        raise ValueError("install the Ubuntu JDK and check java -version")
    java = Path(java).resolve()
    work.mkdir(parents=True, exist_ok=False)
    jars = build_classpath(work, java.with_name("jar"))
    command = [str(java), "-Xms256m", "-Xmx1g", f"-Duser.home={work}",
               *(f"--add-opens=java.base/java.{name}=ALL-UNNAMED"
                 for name in ("util", "lang", "lang.reflect", "text", "time"))]
    sources = DECKS
    if research:
        lineup = load_json(LINEUP)
        if digest(lineup) != LINEUP_DIGEST:
            raise ValueError("lineup changed since review")
        sources = [LINEUP.parent / "clash-2026-12-18" / d["file"] for d in lineup["decks"]]
        clock = "scans" if scans else "matched" if matched else "research"
        command.extend(["-Djava.awt.headless=true", f"-Dforge.benchmark.turnClock={clock}"])
        if no_pruning:
            command.append("-Dforge.benchmark.pruning=false")
            if rollouts == "6":
                command.append("-Dforge.benchmark.rolloutsPerCandidate=6")
    resources = REPO / "forge-gui/res"
    inputs = [*rules_inputs(resources), file_entry(resources / "ai/Default.ai"),
              file_entry(resources / "formats/Casual/Commander.txt"), *(file_entry(deck) for deck in sources)]
    inspection = work / "inspection.json"
    log_path = work / "inspection.log"
    with log_path.open("w") as log:
        inspect_command = [*command, "-cp", os.pathsep.join(map(str, jars)), "forge.view.CommanderBenchmarkChild",
                           "--inspect", inspection, *sources]
        completed = subprocess.run(inspect_command, cwd=DESKTOP, stdout=log, stderr=subprocess.STDOUT)
    if completed.returncode:
        raise ValueError(f"Forge deck inspection exited with {completed.returncode}. See {log_path}")
    verify_inputs(inputs)
    result = load_json(inspection)
    decks = pinned_decks(result, work)
    properties = {digest(p["properties"]) for p in result["participants"]}
    if len(properties) != 1:
        raise ValueError("expected the same AI properties at every seat")
    scripts = ["run_slot.py", "service_scope.py", "process_boundary.py", "runtime_inputs.py", "schedule.py", "report.py",
               "resource_report.py"]
    config = {"version": "COMMANDER_DEV_EXECUTION_V2", "javaCommand": command,
              "classPath": [file_entry(path) for path in jars], "workingDirectory": str(DESKTOP),
              "wallSeconds": 120, "gameSeconds": 90, "cleanupSeconds": 8,
              "deckFiles": decks, "propertiesDigest": properties.pop(),
              "buildFiles": [*inputs, file_entry(inspection), *(file_entry(TOOLS / name) for name in scripts)]}
    if research:
        config.update(wallSeconds=960, gameSeconds=900)
        plan = research_plan(config, lineup, result, no_pruning=no_pruning, rollouts=rollouts)
    else:
        # Replay the published H/M development block, including its launch order.
        plan = {"version": "COMMANDER_PLAN_V1", "executionConfigDigest": digest(config),
                "decks": list(decks), "partition": "development", "condition": "H/M",
                "excludedSeeds": [112345, 12051301],
                "blocks": [{"seed": 12051302, "opponentOrder": 4, "candidateFirst": True}]}
    build_schedule(plan)
    for name, data in (("config", config), ("plan", plan)):
        (work / f"{name}.json").write_text(json.dumps(data, indent=2) + "\n", encoding="utf-8")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("directory", type=Path, help="a new directory for this development replay")
    profiles = parser.add_mutually_exclusive_group()
    profiles.add_argument("--scans", action="store_true",
                          help="prepare V17 matched Doctor comparisons with aggregate MAIN collection counts")
    profiles.add_argument("--matched", action="store_true",
                          help="prepare V16 Doctor comparisons with 90 seconds for either focal policy")
    profiles.add_argument("--research", action="store_true",
                        help="prepare the Doctor challenge with V15 timing and 900/960 s watchdogs")
    parser.add_argument("--no-pruning", action="store_true",
                        help="disable FLAT_MC_PRUNING via JVM flag (requires --scans; leaves Default.ai untouched)")
    parser.add_argument("--rollouts", choices=("4", "6"),
                        help="override FLAT_MC_ROLLOUTS_PER_CANDIDATE when --no-pruning is set")
    args = parser.parse_args()
    try:
        prepare(args.directory.resolve(), research=args.research, matched=args.matched, scans=args.scans,
                no_pruning=args.no_pruning, rollouts=args.rollouts)
    except (OSError, ValueError, KeyError, TypeError, subprocess.CalledProcessError, ET.ParseError) as error:
        parser.exit(2, f"Preparation failed: {error}\n")
    print(f"Prepared four decks, config.json and plan.json in {args.directory.resolve()}")
