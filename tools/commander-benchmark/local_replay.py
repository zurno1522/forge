"""Prepare the published challenge replay or package local results. Never launches a game."""
import argparse
import json
import os
from pathlib import Path
import subprocess
import sys
from zipfile import ZIP_DEFLATED, ZipFile

# The download also works from outside the checkout. Use the runner that built Forge.
TOOLS = Path.cwd() / "tools/commander-benchmark"
if __name__ == "__main__" and not (TOOLS / "prepare_first_run.py").is_file():
    sys.exit("Run this from the Forge checkout, e.g. cd ~/forge-benchmark")
if not (TOOLS / "prepare_first_run.py").is_file():
    TOOLS = Path(__file__).resolve().parent
sys.path.insert(0, str(TOOLS))

import prepare_first_run
from campaign import checksum_name, checksum_value
from runtime_inputs import file_hash
from schedule import build_schedule, load_json
from service_scope import exclusive_root


def prepare(work, source):
    reference = load_json(source / "repaired-owner-block.json")
    prior = reference["plan"]
    if (prior["partition"] != "development" or prior["condition"] != "H/M"
            or prior["blocks"] != [{"seed": 234324971772893, "opponentOrder": 1, "candidateFirst": False}]):
        raise ValueError("expected the archived Doctor challenge block")
    files = {}
    for name, (deck_id, checksum, printings) in reference["deckFiles"].items():
        path = source / "clash-2026-12-18" / name
        if Path(name).name != name or path.suffix != ".dck" or file_hash(path) != checksum:
            raise ValueError(f"changed deck file: {name}")
        files[deck_id] = (path, printings)

    # Older checkouts expose the four input paths as a module setting.
    # Keep the first-run files separate and leave the user's original run intact.
    original = prepare_first_run.DECKS
    try:
        prepare_first_run.DECKS = [files[key][0] for key in prior["decks"]]
        prepare_first_run.prepare(work)
    finally:
        prepare_first_run.DECKS = original
    config = load_json(work / "config.json")
    plan = load_json(work / "plan.json")
    if plan["decks"] != prior["decks"] or any(
            config["deckFiles"][key]["printingsDigest"] != files[key][1] for key in plan["decks"]):
        raise ValueError("inspected cards or printings differ from the archived challenge")
    revision = subprocess.check_output(["git", "rev-parse", "HEAD"], text=True).strip()
    (work / "revision.txt").write_text(revision + "\n")
    replay = dict(prior, executionConfigDigest=plan["executionConfigDigest"])
    build_schedule(replay)
    with (work / "challenge.json").open("x") as stream:
        json.dump(replay, stream, indent=2)
    print(f"Challenge ready in {work}. Use challenge.json for all sessions.")


def pack(work, runs, plan_path):
    with exclusive_root(runs):
        return pack_idle(work, runs, plan_path)


def pack_idle(work, runs, plan_path):
    plan = load_json(plan_path)
    schedule = build_schedule(plan)
    base = runs / schedule["planDigest"]
    if os.path.lexists(runs / "active"):
        raise ValueError("active attempt present. Wait for completion or follow the recovery instructions")
    if not base.is_dir():
        raise ValueError("no results for this plan in " + str(runs))
    files = {"plan.json": plan_path}
    for path in (work / "revision.txt", work / "inspection.json", runs / "campaign.json"):
        if path.is_file():
            files[path.name] = path
    campaign = load_json(runs / "campaign.json") if (runs / "campaign.json").exists() else None
    if campaign and campaign["planDigest"] != base.name:
        raise ValueError("campaign does not match this plan")
    count = 0
    for slot in schedule["slots"]:
        folder = base / slot["id"]
        if (folder / "attempt.json").is_file():
            count += 1
            if campaign:
                checksum = runs / "receipts" / checksum_name(slot["id"])
                expected = checksum_value(base, slot, load_json(folder / "attempt.json"),
                                          campaign["supervision"] == "SYSTEMD_USER")
                if load_json(checksum) != expected:
                    raise ValueError(f"changed campaign receipt for {slot['id']}")
                files[f"receipts/{checksum.name}"] = checksum
            for name in ("attempt.json", "assignment.json", "child.jsonl"):
                path = folder / name
                if path.is_file():
                    files[f"runs/{slot['id']}/{name}"] = path
    if campaign and len(list((runs / "receipts").iterdir())) != count:
        raise ValueError("campaign receipts and attempt count differ")
    if not count:
        raise ValueError("no published attempts to collect")
    reports = {}
    for name, extra in (("report", ["--alpha", "0.05"]), ("resource_report", []),
                        ("rotation_report", [work / "inspection.json"]),
                        ("deadline_report", []), ("search_report", [])):
        script = TOOLS / (name + ".py")
        if not script.exists() and name in ("deadline_report", "search_report"):
            print(f"Skipping optional {name} on this checkout")
            continue
        result = subprocess.check_output([sys.executable, "-B", script, plan_path, runs, *extra])
        json.loads(result)
        reports[name + ".json"] = result
    output = work / f"{runs.name}-{count}-attempts.zip"
    with ZipFile(output, "x", compression=ZIP_DEFLATED) as archive:
        for name, path in files.items():
            archive.write(path, name)
        for name, data in reports.items():
            archive.writestr(name, data)
    print(f"Saved {output}")
    return output


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("action", choices=("prepare", "idle", "everyday", "first-run"))
    parser.add_argument("work", type=Path)
    args = parser.parse_args()
    work = args.work.expanduser().resolve()
    try:
        if args.action == "prepare":
            bundled = Path(__file__).resolve().parent / "inputs"
            prepare(work, bundled if bundled.is_dir() else Path.cwd() / "docs/Development/assessments/F4-E2-T1")
        elif args.action == "first-run":
            pack(work, work / "runs", work / "plan.json")
        else:
            pack(work, work / args.action, work / "challenge.json")
    except (OSError, ValueError, TypeError, KeyError, subprocess.CalledProcessError) as error:
        parser.exit(2, f"Local replay stopped: {error}\n")
