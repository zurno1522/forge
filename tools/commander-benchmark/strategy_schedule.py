"""Offline feasibility check for rotating the focal deck in a V1 development pod."""
import argparse
import itertools
import json
from pathlib import Path

from schedule import build_schedule, digest, load_json


def pairs(plan):
    """Key by the actual assignment. Rotation and slot IDs are local to the focal plan."""
    slots = build_schedule(plan)["slots"]
    if plan["partition"] != "development" or plan["condition"] != "H/M":
        raise ValueError("expected a development H/M plan")
    rows = {}
    for first, second in zip(slots[::2], slots[1::2]):
        key = (first["seed"], tuple(first["seats"]))
        if key in rows or key != (second["seed"], tuple(second["seats"])):
            raise ValueError("unpaired or duplicate seating")
        rows[key] = (first, second)
    return rows


def refocus(plan, focal):
    """Re-express each cyclic order from the row where the requested deck sits first."""
    original = pairs(plan)
    if focal not in plan["decks"]:
        raise ValueError("unknown focal deck")
    others = [deck for deck in plan["decks"] if deck != focal]
    orders = list(itertools.permutations(others))
    blocks = []
    for (seed, seats), (first, _) in original.items():
        if seats[0] == focal:
            blocks.append(dict(seed=seed, opponentOrder=orders.index(seats[1:]),
                               candidateFirst=first["arm"] == "candidate"))
    return dict(plan, decks=[focal, *others], blocks=blocks)


def align(reference, other):
    """Require complete matched rows, preserving exact seed, arm order and runtime binding."""
    source, target = pairs(reference), pairs(other)
    if (reference["executionConfigDigest"] != other["executionConfigDigest"]
            or reference["excludedSeeds"] != other["excludedSeeds"]):
        raise ValueError("runtime binding or reservations differ")
    if source.keys() != target.keys():
        raise ValueError("different seeds or absolute seats")
    result = []
    for key, baseline in source.items():
        matched = target[key]
        if [s["arm"] for s in baseline] != [s["arm"] for s in matched]:
            raise ValueError("different arm order")
        result.append((baseline, matched))
    return result


def preview(plan):
    rows = pairs(plan)
    variants = []
    for focal in plan["decks"]:
        variant = refocus(plan, focal)
        matched = align(plan, variant)
        variants.append(dict(focal=focal, planDigest=digest(variant), matchedPairs=len(matched),
                             changedRotation=sum(a[0]["rotation"] != b[0]["rotation"] for a, b in matched)))
    count = len(rows) * len(variants)
    return dict(version="COMMANDER_STRATEGY_PREVIEW_V1", referenceDigest=digest(plan),
                blocks=len(plan["blocks"]), distinctSeatingsWithSeed=len(rows), variants=variants,
                plannedPairs=count, repeatedControlAssignments=count - len(rows),
                plannedSlots=2 * count)


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("plan", type=Path)
    try:
        print(json.dumps(preview(load_json(parser.parse_args().plan)), indent=2))
    except (OSError, TypeError, ValueError) as error:
        parser.exit(2, f"Strategy preview stopped: {error}\n")
