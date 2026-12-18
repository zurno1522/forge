"""Reconcile full heuristic Commander development traces with planned control rotations."""
import argparse
from collections import Counter
import json
from pathlib import Path
import zlib

from schedule import build_schedule, effective_seed, load_json
from turn_report import number, summarize


def trace_game(path):
    """Read one stream once, using the turn report's validated participant mapping."""
    start = None
    plays = {pid: {"landsByOwnTurn": [], "spellsCast": 0, "commanderNameCasts": [],
                   "sourcedDestructions": []} for pid in range(1, 5)}
    pending = {pid: [] for pid in plays}
    battlefield = {}
    damage = {pid: [] for pid in plays}

    def observe(row, players, seats, active):
        nonlocal start
        kind = row["type"]
        if kind == "ZONE_CHANGE":
            card = number(row["card"]["id"])
            if row.get("to", {}).get("zone") == "Battlefield":
                battlefield[card] = {pid: seat["turnsBegun"] for pid, seat in seats.items()}
            else:
                battlefield.pop(card, None)
            return
        if kind == "PLAYER_DAMAGED" and row["combat"] is True and number(row["amount"]) > 0:
            pid = players[number(row["player"]["id"])]
            source = row.get("source")
            entry = battlefield.get(number(source["id"])) if source else None
            damage[pid].append({
                "source": source.get("name") if source else None,
                "amount": row["amount"],
                "recipientTurnsBegunSinceEntry": seats[pid]["turnsBegun"] - entry[pid] if entry else None,
            })
            return
        if kind == "PLAYER_LOST":
            pid = players[number(row["player"]["id"])]
            seats[pid]["loss"]["combatDamageThisTurn"] = list(damage[pid])
            return
        if kind == "TURN_BEGAN":
            for hits in damage.values():
                hits.clear()
            if start is None:
                start = active
            lands = plays[active]["landsByOwnTurn"]
            if len(lands) < 3:
                lands.append(0)
            return
        if kind not in ("LAND_PLAYED", "CARD_DESTROYED", "STACK_ADDED"):
            return
        if kind == "STACK_ADDED" and (row["kind"] != "SPELL" or row["copied"] is True):
            return
        ref = row["controller"] if kind == "CARD_DESTROYED" else row["player"]
        pid = players[number(ref["id"])]
        play = plays[pid]
        turn = number(row["turn"])
        if turn != sum(seat["turnsBegun"] for seat in seats.values()):
            raise ValueError("play on unexpected global turn")
        if kind == "LAND_PLAYED":
            own = seats[pid]["turnsBegun"]
            if pid == active and 1 <= own <= 3:
                play["landsByOwnTurn"][own - 1] += 1
        elif kind == "CARD_DESTROYED":
            source = row.get("cause", {}).get("source")
            if source is not None and source.get("name"):
                hit = {"turn": turn, "card": row["card"]["name"], "source": source["name"],
                       "nextSpell": None}
                play["sourcedDestructions"].append(hit)
                pending[pid].append(hit)
        else:
            if row["copied"] is not False:
                raise ValueError("invalid spell copy flag")
            name = row["source"]["name"]
            play["spellsCast"] += 1
            if name in seats[pid]["commanders"]:
                play["commanderNameCasts"].append(name)
            for hit in pending[pid]:
                hit["nextSpell"] = {"name": name, "turn": turn}
            pending[pid].clear()

    game = summarize(path, observe=observe)
    seats = game["seats"]
    if (game["pilotMode"] != "HEURISTIC" or any(s["aiProfile"] != "Default" for s in seats)
            or [s["participantId"] for s in seats] != [1, 2, 3, 4]):
        raise ValueError("expected four ordered Default heuristic seats")
    game["startingParticipantId"] = start
    for seat in seats:
        seat.update(plays[seat["participantId"]])
    return game


def review(plan, paths):
    schedule = build_schedule(plan)
    if plan["partition"] != "development" or plan["condition"] != "H/H":
        raise ValueError("control review requires a development H/H plan")
    slots = [s for s in schedule["slots"] if s["arm"] == "control"]
    by_matchup = {(s["seed"], tuple(s["seats"])): s["id"] for s in slots}
    observed = {}
    revisions = set()
    for path in paths:
        game = trace_game(path)
        effective_seed(game["seed"])  # Validate the signed long, match the exact original value below.
        key = by_matchup.get((game["seed"], tuple(s["deckSha256"] for s in game["seats"])))
        if key is None or key in observed:
            raise ValueError(f"foreign or duplicate control rotation: {path}")
        revisions.add(game["engineRevision"])
        if len(revisions) > 1:
            raise ValueError("mixed reported engine revisions in control traces")
        observed[key] = game
    games = []
    for slot in slots:
        key = slot["id"]
        game = observed.get(key, {"status": "MISSING_TRACE", "seed": slot["seed"]})
        games.append({"id": key, **game})
    return {"version": "COMMANDER_CONTROL_REVIEW_V1", "planDigest": schedule["planDigest"],
            "assignedControls": len(slots), "statuses": dict(Counter(g["status"] for g in games)),
            "games": games}


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("plan", type=Path)
    parser.add_argument("traces", type=Path, nargs="+")
    args = parser.parse_args()
    try:
        print(json.dumps(review(load_json(args.plan), args.traces), indent=2, allow_nan=False))
    except (KeyError, TypeError, ValueError, OSError, EOFError, zlib.error) as error:
        parser.exit(2, f"{error}\n")
