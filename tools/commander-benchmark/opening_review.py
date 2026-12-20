"""Compare observed deals and kept hands across two matched H/H control lineups."""
import argparse
from collections import Counter
import json
from pathlib import Path
import zlib

from schedule import build_schedule, effective_seed, load_json
from turn_report import number, read_opening, summarize


def card_name(card):
    name = card["name"]
    if not isinstance(name, str) or not name:
        raise ValueError("missing opening card name")
    return name


def opening(path, *, opening_only=False):
    deals = {i: [] for i in range(1, 5)}
    held = {seat: [] for seat in deals}
    draws = Counter()
    shuffles = Counter()
    hands = {}
    started = False

    def observe(row, players, seats, active):
        nonlocal started
        kind = row["type"]
        if kind == "TURN_BEGAN":
            started = True
        if started or not players:
            # Shuffles before GAME_STARTED are part of setup, not mulligans.
            return
        if kind == "ZONE_CHANGE":
            src, dest = row.get("from") or {}, row.get("to") or {}
            zones = src.get("zone"), dest.get("zone")
            if "Hand" not in zones:
                return
            hand, other = (dest, src) if zones[1] == "Hand" else (src, dest)
            seat = players[number(hand["player"]["id"])]
            if seat in hands:
                return
            if other.get("zone") != "Library" or players[number(other["player"]["id"])] != seat:
                raise ValueError("expected opening movement between hand and own library")
            name = card_name(row["card"])
            if zones[0] == "Library":
                if draws[seat] == 7:
                    raise ValueError("extra opening draw without a shuffle")
                draws[seat] += 1
                held[seat].append(name)
                if not shuffles[seat]:
                    deals[seat].append(name)
            else:
                if draws[seat] != 7 or name not in held[seat]:
                    raise ValueError("invalid opening hand return")
                held[seat].remove(name)
        elif kind == "SHUFFLE":
            seat = players[number(row["player"]["id"])]
            if seat in hands:
                return
            if any(len(cards) != 7 for cards in deals.values()):
                raise ValueError("redraw before complete initial deals")
            if draws[seat] != 7 or held[seat]:
                raise ValueError("shuffle without a full hand return")
            draws[seat] = 0
            shuffles[seat] += 1
        elif kind == "STARTING_HAND_FINALIZED":
            seat = players[number(row["player"]["id"])]
            if seat in hands or len(deals[seat]) != 7:
                raise ValueError("duplicate final hand or incomplete deal")
            names = sorted(card_name(card) for card in row["cards"])
            if len(names) != number(row["handSize"]):
                raise ValueError("inconsistent final hand size")
            count = number(row["mulligans"])
            if (count != shuffles[seat] or draws[seat] != 7
                    or len(names) != 7 - max(0, count - 1) or sorted(held[seat]) != names):
                raise ValueError("kept hand contradicts deal or redraw history")
            hands[seat] = (names, count)

    game = read_opening(path, observe=observe) if opening_only else summarize(path, observe=observe)
    if (game["pilotMode"] != "HEURISTIC" or any(s["aiProfile"] != "Default" for s in game["seats"])
            or [s["participantId"] for s in game["seats"]] != [1, 2, 3, 4]):
        raise ValueError("expected ordered Default heuristic seats")
    if (started or game["status"] == "NORMAL") and len(hands) != 4:
        raise ValueError("missing final opening hands")
    effective_seed(game["seed"])
    key = (game["seed"], tuple(s["deckSha256"] for s in game["seats"]))
    if opening_only:
        facts = {"status": "OPENING_ONLY", "openingSha256": game["openingSha256"],
                 "startingParticipantId": game["startingParticipantId"]}
    else:
        facts = {"status": game["status"], "traceSha256": game["traceSha256"]}
    facts["mulligans"] = [hands[i][1] if i in hands else None for i in deals]
    return key, game["engineRevision"], facts, deals, hands


def review(left, right, paths, *, opening_only=False):
    plans = (left, right)
    schedules = [build_schedule(plan) for plan in plans]
    if any(p["partition"] != "development" or p["condition"] != "H/H" for p in plans):
        raise ValueError("expected development H/H plans")
    if (left["blocks"] != right["blocks"] or
            sum(a != b for a, b in zip(left["decks"], right["decks"])) != 1):
        raise ValueError("expected identical blocks and one deck substitution")
    controls = [[s for s in schedule["slots"] if s["arm"] == "control"] for schedule in schedules]
    assigned = {(s["seed"], tuple(s["seats"])) for group in controls for s in group}
    observed = {}
    revisions = set()
    for path in paths:
        key, revision, *data = opening(path, opening_only=opening_only)
        if key not in assigned or key in observed:
            raise ValueError(f"foreign or duplicate opening trace: {path}")
        observed[key] = data
        revisions.add(revision)
    if len(revisions) > 1:
        raise ValueError("mixed engine revisions")

    missing = ({"status": "MISSING_TRACE"}, {}, {})
    pairs = []
    for a, b in zip(*controls, strict=True):
        sides = [observed.get((s["seed"], tuple(s["seats"])), missing) for s in (a, b)]
        (_, deals_a, hands_a), (_, deals_b, hands_b) = sides
        seats = []
        for seat, (d1, d2) in enumerate(zip(a["seats"], b["seats"]), 1):
            if d1 != d2:
                continue
            dealt = kept = None
            if len(deals_a.get(seat, [])) == len(deals_b.get(seat, [])) == 7:
                dealt = deals_a[seat] == deals_b[seat]
            if seat in hands_a and seat in hands_b:
                kept = hands_a[seat][0] == hands_b[seat][0]
            seats.append({"seat": seat, "deckSha256": d1, "sameDeal": dealt, "sameKeep": kept})
        pairs.append({"id": a["id"], "seed": a["seed"], "left": sides[0][0], "right": sides[1][0],
                      "unchangedSeats": seats})
    version = "COMMANDER_OPENING_PREFIX_V1" if opening_only else "COMMANDER_OPENING_REVIEW_V1"
    return {"version": version, "planDigests": [s["planDigest"] for s in schedules],
            "engineRevision": next(iter(revisions), None), "pairs": pairs}


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("left", type=Path)
    parser.add_argument("right", type=Path)
    parser.add_argument("traces", type=Path, nargs="+")
    parser.add_argument("--opening-only", action="store_true",
                        help="inspect only through the first TURN_BEGAN, even on a complete trace")
    args = parser.parse_args()
    try:
        print(json.dumps(review(load_json(args.left), load_json(args.right), args.traces,
                                opening_only=args.opening_only), indent=2))
    except (KeyError, TypeError, ValueError, OSError, EOFError, zlib.error) as error:
        parser.exit(2, f"{error}\n")
