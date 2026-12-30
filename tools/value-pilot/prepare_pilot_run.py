"""Prepare fresh Doctor/Yasmin development collection (--collect) or M/MV evaluation (--evaluate) runs."""
import argparse
import json
import os
from pathlib import Path
import random
import secrets
import shutil
import subprocess
import sys
import xml.etree.ElementTree as ET

REPO = Path(__file__).resolve().parents[2]
BENCH_TOOLS = REPO / "tools/commander-benchmark"
if str(BENCH_TOOLS) not in sys.path:
    sys.path.insert(0, str(BENCH_TOOLS))

from prepare_first_run import DESKTOP, build_classpath, file_entry, pinned_decks, rules_inputs
from run_slot import checked_config
from runtime_inputs import verify_inputs
from schedule import audit_seed_history, build_schedule, digest, effective_seed, load_json
from split_review import LINEUP, LINEUP_DIGEST, check_lineup

from schema import load_json as load_model_json, validate_model

BASELINE_PLAN = LINEUP.parents[1] / "F4-E4-T1/clash-reliability-plan.json"
BENCH_SCRIPTS = (
    "run_slot.py", "service_scope.py", "process_boundary.py", "runtime_inputs.py",
    "schedule.py", "report.py", "resource_report.py",
)


def gather_excluded_seeds(prior_plans=()):
    """Union every previously excluded or scheduled effective 48-bit seed from baseline + prior plans."""
    seen = {}
    for path in (BASELINE_PLAN, *prior_plans):
        prior = load_json(Path(path))
        for seed in prior.get("excludedSeeds", []):
            seen.setdefault(effective_seed(seed), seed)
        for block in prior.get("blocks", []):
            seed = block["seed"]
            seen.setdefault(effective_seed(seed), seed)
    return [seen[k] for k in sorted(seen)]


def sample_blocks(count, excluded_seeds, *, rng=None):
    if count <= 0:
        raise ValueError("blocks must be positive")
    reserved = {effective_seed(s) for s in excluded_seeds}
    blocks = []
    for _ in range(count):
        while True:
            seed = rng.randrange(1, 1 << 48) if rng is not None else (secrets.randbits(48) or 1)
            eff = effective_seed(seed)
            if eff not in reserved:
                reserved.add(eff)
                break
        order = rng.randrange(6) if rng is not None else secrets.randbelow(6)
        cand_first = bool(rng.randrange(2)) if rng is not None else bool(secrets.randbits(1))
        blocks.append({"seed": seed, "opponentOrder": order, "candidateFirst": cand_first})
    return blocks


def prepare_pilot(work, *, mode, blocks, value_model=None, exclude_plans=(),
                  game_seconds=360, wall_seconds=420, cleanup_seconds=10, rng_seed=None):
    if mode not in ("collect", "evaluate"):
        raise ValueError("mode must be 'collect' or 'evaluate'")
    if mode == "evaluate" and value_model is None:
        raise ValueError("--evaluate requires --value-model")
    if mode == "collect" and value_model is not None:
        raise ValueError("--value-model is only allowed with --evaluate")
    if game_seconds <= 0 or wall_seconds <= game_seconds:
        raise ValueError("require 0 < game_seconds < wall_seconds")

    model_entry = None
    if value_model is not None:
        model_path = Path(value_model).resolve()
        validate_model(load_model_json(model_path))
        model_entry = file_entry(model_path)

    java = shutil.which("java")
    if java is None:
        raise ValueError("install the Ubuntu JDK and check java -version")
    java = Path(java).resolve()

    lineup = load_json(LINEUP)
    if digest(lineup) != LINEUP_DIGEST:
        raise ValueError("Doctor challenge lineup changed since review")
    sources = [LINEUP.parent / "clash-2026-12-18" / d["file"] for d in lineup["decks"]]

    work.mkdir(parents=True, exist_ok=False)
    jars = build_classpath(work, java.with_name("jar"))
    command = [
        str(java), "-Xms256m", "-Xmx1g", f"-Duser.home={work}",
        "-Djava.awt.headless=true",
        *(f"--add-opens=java.base/java.{name}=ALL-UNNAMED"
          for name in ("util", "lang", "lang.reflect", "text", "time")),
    ]
    if mode == "collect":
        command.append("-Dforge.benchmark.valueSnapshots=true")

    resources = REPO / "forge-gui/res"
    inputs = [
        *rules_inputs(resources),
        file_entry(resources / "ai/Default.ai"),
        file_entry(resources / "formats/Casual/Commander.txt"),
        *(file_entry(deck) for deck in sources),
    ]
    inspection = work / "inspection.json"
    log_path = work / "inspection.log"
    with log_path.open("w", encoding="utf-8") as log:
        inspect_cmd = [
            *command, "-cp", os.pathsep.join(map(str, jars)),
            "forge.view.CommanderBenchmarkChild", "--inspect", inspection, *sources,
        ]
        completed = subprocess.run(inspect_cmd, cwd=DESKTOP, stdout=log, stderr=subprocess.STDOUT)
    if completed.returncode:
        raise ValueError(f"Forge deck inspection exited with {completed.returncode}. See {log_path}")
    verify_inputs(inputs)
    result = load_json(inspection)
    decks = pinned_decks(result, work)
    properties = {digest(p["properties"]) for p in result["participants"]}
    if len(properties) != 1:
        raise ValueError("expected identical Default AI properties at every seat")

    config = {
        "version": "COMMANDER_DEV_EXECUTION_V2",
        "javaCommand": command,
        "classPath": [file_entry(path) for path in jars],
        "workingDirectory": str(DESKTOP),
        "wallSeconds": wall_seconds,
        "gameSeconds": game_seconds,
        "cleanupSeconds": cleanup_seconds,
        "deckFiles": decks,
        "propertiesDigest": properties.pop(),
        "buildFiles": [
            *inputs,
            file_entry(inspection),
            *(file_entry(BENCH_TOOLS / name) for name in BENCH_SCRIPTS),
        ],
    }
    if model_entry is not None:
        config["valueModel"] = model_entry

    deck_order = check_lineup(config, lineup)
    prior_paths = [BASELINE_PLAN, *(Path(p) for p in exclude_plans)]
    excluded = gather_excluded_seeds(exclude_plans)
    rng = random.Random(rng_seed) if rng_seed is not None else None
    plan = {
        "version": "COMMANDER_PLAN_V1",
        "executionConfigDigest": digest(config),
        "decks": deck_order,
        "partition": "development",
        "condition": "M/MV" if mode == "evaluate" else "H/M",
        "excludedSeeds": excluded,
        "blocks": sample_blocks(blocks, excluded, rng=rng),
    }
    build_schedule(plan)
    audit_seed_history(plan, prior_paths, ())
    checked_config(plan, config)
    for name, data in (("config", config), ("plan", plan)):
        (work / f"{name}.json").write_text(json.dumps(data, indent=2) + "\n", encoding="utf-8")
    return plan, config


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("directory", type=Path, help="new output directory for plan.json and config.json")
    mode = parser.add_mutually_exclusive_group(required=True)
    mode.add_argument("--collect", action="store_true", help="prepare fresh H/M blocks with MAIN2 VALUE_STATE_V1 snapshots")
    mode.add_argument("--evaluate", action="store_true", help="prepare fresh M/MV blocks comparing Frozen MC vs MC+Value")
    parser.add_argument("--blocks", type=int, required=True, help="number of 8-game blocks to sample")
    parser.add_argument("--value-model", type=Path, help="validated VALUE_GBDT_V1 JSON path (required with --evaluate)")
    parser.add_argument("--exclude-plan", type=Path, action="append", default=[],
                        help="additional prior plan.json whose seeds must be excluded")
    parser.add_argument("--game-seconds", type=int, default=360)
    parser.add_argument("--wall-seconds", type=int, default=420)
    args = parser.parse_args()
    try:
        prepare_pilot(
            args.directory.resolve(),
            mode="evaluate" if args.evaluate else "collect",
            blocks=args.blocks,
            value_model=args.value_model,
            exclude_plans=args.exclude_plan,
            game_seconds=args.game_seconds,
            wall_seconds=args.wall_seconds,
        )
    except (OSError, ValueError, KeyError, TypeError, subprocess.CalledProcessError, ET.ParseError) as error:
        parser.exit(2, f"Preparation failed: {error}\n")
    print(f"Prepared {args.blocks} blocks ({args.blocks * 8} games) in {args.directory.resolve()}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
