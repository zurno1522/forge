"""Prepare the documented local Doctor Who development matchup after the Maven build."""
import argparse
import json
import os
from pathlib import Path
import shutil
import subprocess
import xml.etree.ElementTree as ET

from runtime_inputs import file_hash
from schedule import build_schedule, digest, load_json

TOOLS = Path(__file__).resolve().parent
REPO = TOOLS.parents[1]
DESKTOP = REPO / "forge-gui-desktop"
FIXTURES = REPO / "tools/decision-records/hardening/decks"
PRECONS = REPO / "forge-gui/res/quest/commanderprecons"
DECKS = [FIXTURES / "doctor-who.dck", PRECONS / "Token Triumph [SCD] [2022].dck",
         FIXTURES / "ur-dragon-draconic-domination.dck", PRECONS / "Draconic Destruction [SCD] [2022].dck"]


def file_entry(path):
    return {"path": str(path), "sha256": file_hash(path)}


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


def prepare(work):
    java = shutil.which("java")
    if java is None:
        raise ValueError("install the Ubuntu JDK and check java -version")
    java = Path(java).resolve()
    work.mkdir(parents=True, exist_ok=False)
    jars = build_classpath(work, java.with_name("jar"))
    command = [str(java), "-Xms256m", "-Xmx1g", f"-Duser.home={work}",
               *(f"--add-opens=java.base/java.{name}=ALL-UNNAMED"
                 for name in ("util", "lang", "lang.reflect", "text", "time"))]
    inspection = work / "inspection.json"
    log_path = work / "inspection.log"
    with log_path.open("w") as log:
        inspect_command = [*command, "-cp", os.pathsep.join(map(str, jars)), "forge.view.CommanderBenchmarkChild",
                           "--inspect", inspection, *DECKS]
        completed = subprocess.run(inspect_command, cwd=DESKTOP, stdout=log, stderr=subprocess.STDOUT)
    if completed.returncode:
        raise ValueError(f"Forge deck inspection exited with {completed.returncode}. See {log_path}")
    result = load_json(inspection)
    for check in result["formatChecks"]:
        rules = check["rules"]
        if rules["deckConformanceProblem"] or rules["cardsOutsideFormat"]:
            raise ValueError(f"deck failed inspection at seat {check['seat']}: {rules}")
    participants = sorted(result["participants"], key=lambda p: p["seat"])
    if [p["seat"] for p in participants] != [1, 2, 3, 4]:
        raise ValueError("expected four inspected seats")
    properties = {digest(p["properties"]) for p in participants}
    if len(properties) != 1:
        raise ValueError("expected the same AI properties at every seat")
    decks = {digest(p["deck"]): file_entry(path) for p, path in zip(participants, DECKS)}
    scripts = ["run_slot.py", "service_scope.py", "process_boundary.py", "runtime_inputs.py", "schedule.py", "report.py"]
    config = {"version": "COMMANDER_DEV_EXECUTION_V1", "javaCommand": command,
              "classPath": [file_entry(path) for path in jars], "workingDirectory": str(DESKTOP),
              "wallSeconds": 120, "gameSeconds": 90, "cleanupSeconds": 8,
              "deckFiles": decks, "propertiesDigest": properties.pop(),
              "buildFiles": [file_entry(REPO / "forge-gui/res/ai/Default.ai"),
                             *(file_entry(TOOLS / name) for name in scripts)]}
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
    args = parser.parse_args()
    try:
        prepare(args.directory.resolve())
    except (OSError, ValueError, subprocess.CalledProcessError, ET.ParseError) as error:
        parser.exit(2, f"Preparation failed: {error}\n")
    print(f"Prepared four decks, config.json and plan.json in {args.directory.resolve()}")
