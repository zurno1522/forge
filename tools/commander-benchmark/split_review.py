"""Joint offline preflight for the Doctor challenge. Never releases or runs games."""
import argparse
import json
from pathlib import Path
import zlib

from schedule import audit_seed_history, build_schedule, digest, effective_seed, load_json

CORPUS = Path(__file__).resolve().parents[2] / "docs/Development/assessments/F4-E2-T1"
HISTORY = CORPUS / "development-seeds.json"
LINEUP = CORPUS / "doctor-challenge-v1.json"
LINEUP_DIGEST = "ea287b87d52541f17b94d91e4a0e4e9d784047850014e20124649865631cb8fb"


def check_lineup(config, lineup):
    """Compare declared identities. Live file verification remains a runner responsibility."""
    if config.get("version") != "COMMANDER_DEV_EXECUTION_V2" or config.get("propertiesDigest") != lineup["propertiesDigest"]:
        raise ValueError("expected inspected V2 config with reviewed Default properties")
    decks = {d["deckSha256"]: d for d in lineup["decks"]}
    if config["deckFiles"].keys() != decks.keys():
        raise ValueError("configured decks differ from reviewed lineup")
    for key, deck in decks.items():
        entry = config["deckFiles"][key]
        if (entry.get("kind", "FILE") != "FILE" or entry.get("sha256") != deck["registrationSha256"]
                or entry.get("printingsDigest") != deck["printingsDigest"]):
            raise ValueError(f"registration or printings differ for {deck['family']}")

    trees = {}
    sources = set()
    for entry in config["buildFiles"]:
        name = Path(entry["path"]).name
        if entry.get("kind", "FILE") == "DIRECTORY_TREE_V1":
            if name in trees:
                raise ValueError(f"duplicate resource tree: {name}")
            trees[name] = entry["sha256"]
        elif entry.get("kind", "FILE") == "FILE":
            sources.add((name, entry["sha256"]))
        else:
            raise ValueError("unknown build input kind")
    if trees != lineup["resourceTrees"]:
        raise ValueError("resource trees differ from reviewed lineup")
    for deck in decks.values():
        if (deck["file"], deck["fileSha256"]) not in sources:
            raise ValueError(f"missing reviewed snapshot for {deck['family']}")
    return list(decks)


def audit_reservations(history, *, inventories=(), plans=(), traces=(), manifests=()):
    """Carry forward both assigned blocks and unused reservations from prior plans."""
    for path in plans:
        prior = load_json(path)
        build_schedule(prior)
        for seed in prior["excludedSeeds"]:
            if effective_seed(seed) not in history:
                raise ValueError(f"{path}: missing prior reservation {seed}")
        for block in prior["blocks"]:
            if effective_seed(block["seed"]) not in history:
                raise ValueError(f"{path}: missing prior block seed {block['seed']}")
    audit_seed_history({"excludedSeeds": sorted(history)}, [], traces, [HISTORY, *inventories], manifests)


def review(calibration, evaluation, config, *, inventories=(), plans=(), traces=(), manifests=()):
    lineup = load_json(LINEUP)
    if digest(lineup) != LINEUP_DIGEST:
        raise ValueError("lineup changed since review")
    decks = check_lineup(config, lineup)
    config_id = digest(config)
    partitions = {}
    seeds = {}
    excluded = {}
    for role, plan in (("calibration", calibration), ("evaluation", evaluation)):
        schedule = build_schedule(plan)
        if plan["partition"] != role or plan["condition"] != "H/M":
            raise ValueError(f"expected {role} H/M plan")
        if plan["decks"] != decks or plan["executionConfigDigest"] != config_id:
            raise ValueError(f"{role} lineup order or execution config changed")
        seeds[role] = {effective_seed(b["seed"]) for b in plan["blocks"]}
        excluded[role] = {effective_seed(n) for n in plan["excludedSeeds"]}
        partitions[role] = {"planDigest": schedule["planDigest"], "blocks": len(seeds[role]),
                            "assignedGames": len(schedule["slots"])}

    if seeds["calibration"] & seeds["evaluation"]:
        raise ValueError("calibration and evaluation share an effective game seed")
    for role, other in (("calibration", "evaluation"), ("evaluation", "calibration")):
        if not seeds[other] <= excluded[role]:
            raise ValueError(f"{role} must exclude every {other} seed")
    history = excluded["calibration"] - seeds["evaluation"]
    if history != excluded["evaluation"] - seeds["calibration"]:
        raise ValueError("plans disagree on prior reservations")

    # Audit only the common history. A sibling's exclusion must never be
    # allowed to satisfy the history requirement for a seed used by that sibling.
    audit_reservations(history, inventories=inventories, plans=plans, traces=traces, manifests=manifests)
    return {"version": "COMMANDER_SPLIT_REVIEW_V1", "lineupDigest": LINEUP_DIGEST,
            "executionConfigDigest": config_id, "partitions": partitions,
            "priorEffectiveSeeds": len(history), "priorEffectiveSeedsDigest": digest(sorted(history))}


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("calibration", type=Path)
    parser.add_argument("evaluation", type=Path)
    parser.add_argument("config", type=Path)
    for kind in ("plan", "inventory", "trace", "manifest"):
        parser.add_argument("--prior-" + kind, type=Path, action="append", default=[])
    args = parser.parse_args()
    try:
        result = review(load_json(args.calibration), load_json(args.evaluation), load_json(args.config),
                        inventories=args.prior_inventory, plans=args.prior_plan,
                        traces=args.prior_trace, manifests=args.prior_manifest)
    except (OSError, EOFError, zlib.error, KeyError, TypeError, AttributeError, ValueError) as error:
        parser.exit(2, f"Split review stopped: {error}\n")
    print(json.dumps(result, indent=2))


if __name__ == "__main__":
    main()
