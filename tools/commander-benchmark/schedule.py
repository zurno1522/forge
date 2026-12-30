"""Materialize a known-matchup schedule from a predeclared V1 design."""
import argparse
import gzip
import hashlib
import itertools
import json
import re
from pathlib import Path
import zlib


def digest(value):
    encoded = json.dumps(value, sort_keys=True, separators=(",", ":"), allow_nan=False, ensure_ascii=False)
    return hashlib.sha256(encoded.encode("utf-8")).hexdigest()


def unique_fields(pairs):
    result = {}
    for key, value in pairs:
        if key in result:
            raise ValueError(f"duplicate JSON field: {key}")
        result[key] = value
    return result


def load_json(path):
    with path.open(encoding="utf-8") as stream:
        return json.load(stream, object_pairs_hook=unique_fields)


def effective_seed(seed):
    if type(seed) is not int or not -(2**63) <= seed < 2**63:
        raise ValueError("game seed must be a signed Java long")
    return seed % (2**48)


def build_schedule(plan):
    """Each block has an independently supplied seed and pre-sampled opponent order."""
    fields = {"version", "executionConfigDigest", "decks", "partition", "condition", "excludedSeeds", "blocks"}
    if not isinstance(plan, dict) or plan.keys() != fields or plan["version"] != "COMMANDER_PLAN_V1":
        raise ValueError("expected a COMMANDER_PLAN_V1 plan with all required fields")
    if plan["partition"] not in ("development", "calibration", "evaluation"):
        raise ValueError("unknown partition")
    if plan["condition"] not in ("H/H", "H/M", "M/MV"):
        raise ValueError("unknown comparison condition")
    config = plan["executionConfigDigest"]
    if not isinstance(config, str) or not re.fullmatch("[a-f0-9]{64}", config):
        raise ValueError("expected a frozen execution configuration SHA-256 digest")
    decks = plan["decks"]
    if (not isinstance(decks, list) or len(decks) != 4
            or not all(isinstance(d, str) and re.fullmatch("[a-f0-9]{64}", d) for d in decks)
            or len(set(decks)) != 4):
        raise ValueError("expected four distinct canonical deck SHA-256 digests, focal first")
    if not isinstance(plan["excludedSeeds"], list):
        raise ValueError("excludedSeeds must list previously used or reserved game seeds")
    reserved = {effective_seed(seed) for seed in plan["excludedSeeds"]}
    blocks = plan["blocks"]
    if not isinstance(blocks, list) or not blocks:
        raise ValueError("expected at least one block")
    slots = []
    orders = list(itertools.permutations(decks[1:]))
    for index, block in enumerate(blocks):
        if not isinstance(block, dict) or block.keys() != {"seed", "opponentOrder", "candidateFirst"}:
            raise ValueError(f"invalid block {index}")
        seed = effective_seed(block["seed"])
        if seed in reserved:
            raise ValueError(f"effective Java game seed reused in block {index}")
        reserved.add(seed)
        order = block["opponentOrder"]
        if type(order) is not int or not 0 <= order < len(orders) or type(block["candidateFirst"]) is not bool:
            raise ValueError(f"invalid opponent/arm order in block {index}")
        seats = [decks[0], *orders[order]]
        for rotation in range(4):
            arms = ["control", "candidate"]
            if block["candidateFirst"] != bool(rotation % 2):
                arms.reverse()
            for arm in arms:
                policies = ["H"] * 4
                if arm == "candidate" and plan["condition"] == "H/M":
                    policies[rotation] = "M"
                elif plan["condition"] == "M/MV":
                    policies[rotation] = "MV" if arm == "candidate" else "M"
                slots.append({"id": f"{index}/{rotation}/{arm}", "block": index,
                              "rotation": rotation, "arm": arm, "seed": block["seed"],
                              "seats": seats.copy(), "focalSeat": rotation + 1, "policies": policies})
            seats = seats[-1:] + seats[:-1]
    return {"version": "COMMANDER_SCHEDULE_V1", "planDigest": digest(plan), "slots": slots}


def history_stream(path):
    return gzip.open(path, "rb") if path.suffix == ".gz" else path.open("rb")


def check_run_seed(header, source, excluded):
    if not isinstance(header, dict) or header.get("type") != "RUN_STARTED":
        raise ValueError(f"{source}: expected a RUN_STARTED trace header")
    seed = header.get("seed")
    try:
        effective = effective_seed(seed)
    except ValueError as error:
        raise ValueError(f"{source}: {error}") from error
    if effective not in excluded:
        raise ValueError(f"{source} seed {seed} missing from excludedSeeds")


def audit_seed_history(plan, prior_plans, prior_traces, prior_inventories=(), prior_manifests=()):
    """Require the frozen exclusion list to cover each supplied historical seed."""
    excluded = {effective_seed(seed) for seed in plan["excludedSeeds"]}
    for path in prior_inventories:
        history = load_json(path)
        if (not isinstance(history, dict) or history.keys() != {"version", "sources"}
                or history["version"] != "COMMANDER_SEED_HISTORY_V1"
                or not isinstance(history["sources"], dict) or not history["sources"]):
            raise ValueError(f"{path}: expected a nonempty COMMANDER_SEED_HISTORY_V1 inventory")
        for source, seeds in history["sources"].items():
            if not source.strip() or not isinstance(seeds, list) or not seeds:
                raise ValueError(f"{path}: each named source must list its exposed seeds")
            for seed in seeds:
                if effective_seed(seed) not in excluded:
                    raise ValueError(f"{path}: {source} seed {seed} missing from excludedSeeds")
    for path in prior_plans:
        previous = load_json(path)
        build_schedule(previous)
        for block in previous["blocks"]:
            if effective_seed(block["seed"]) not in excluded:
                raise ValueError(f"{path}: prior block seed {block['seed']} missing from excludedSeeds")
    for path in prior_traces:
        with history_stream(path) as stream:
            header = json.loads(stream.readline().decode("utf-8"), object_pairs_hook=unique_fields)
        check_run_seed(header, f"{path}: prior trace", excluded)
    for path in prior_manifests:
        with history_stream(path) as stream:
            manifest = json.load(stream, object_pairs_hook=unique_fields)
        if (not isinstance(manifest, dict) or type(manifest.get("datasetSchemaVersion")) is not int
                or manifest["datasetSchemaVersion"] not in (1, 2)
                or not isinstance(manifest.get("inputs"), list) or not manifest["inputs"]):
            raise ValueError(f"{path}: expected a V1 or V2 decision manifest with run inputs")
        for index, header in enumerate(manifest["inputs"]):
            check_run_seed(header, f"{path}: input {index}", excluded)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("plan", type=Path)
    parser.add_argument("--prior-plan", type=Path, action="append", default=[], help="verify exclusions against all blocks")
    parser.add_argument("--prior-trace", type=Path, action="append", default=[], help="verify exclusion of a recorded run seed")
    parser.add_argument("--prior-manifest", type=Path, action="append", default=[],
                        help="check all run inputs of a decision export manifest (.json or .json.gz)")
    parser.add_argument("--prior-inventory", type=Path, action="append", default=[],
                        help="verify exclusions against a curated inventory of exposed seeds")
    args = parser.parse_args()
    try:
        plan = load_json(args.plan)
        schedule = build_schedule(plan)
        audit_seed_history(plan, args.prior_plan, args.prior_trace, args.prior_inventory, args.prior_manifest)
        print(json.dumps(schedule, indent=2))
    except (OSError, EOFError, zlib.error, ValueError) as error:
        parser.exit(2, f"{error}\n")


if __name__ == "__main__":
    main()
