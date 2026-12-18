"""Reconcile full heuristic Commander development traces with planned control rotations."""
import argparse
from collections import Counter
import json
from pathlib import Path
import zlib

from schedule import build_schedule, effective_seed, load_json
from turn_report import number, summarize


def origin_zone(origin):
    zone = "UNKNOWN" if origin is None else origin["zone"]
    if not isinstance(zone, str) or not zone:
        raise ValueError("invalid origin zone")
    return zone


def record_activity(row, counts):
    """Attribute declarations and uncopied stack additions to the supplied actor."""
    commanders = counts["byCommanderName"]
    if row["type"] == "ATTACKERS_DECLARED":
        for group in row["groups"]:
            for attacker in group["attackers"]:
                if attacker["name"] in commanders:
                    commanders[attacker["name"]]["attacks"] += 1
    elif row["kind"] == "SPELL":
        counts["castsByZone"][origin_zone(row.get("castFrom"))] += 1
    else:
        field = {"ACTIVATED_ABILITY": "activations", "TRIGGERED_ABILITY": "triggers"}[row["kind"]]
        name = row["source"]["name"]
        if name in commanders:
            commanders[name][field] += 1


def trace_game(path, *, activity=False):
    """Read one stream once, using the turn report's validated participant mapping."""
    start = None
    plays = {pid: {"landsByOwnTurn": [], "spellsCast": 0, "commanderNameCasts": [],
                   "sourcedDestructions": []} for pid in range(1, 5)}
    pending = {pid: [] for pid in plays}
    battlefield = {}
    entries = {}
    damage = {pid: [] for pid in plays}
    play_events = {"LAND_PLAYED", "CARD_DESTROYED", "STACK_ADDED"}
    if activity:
        play_events.add("ATTACKERS_DECLARED")

    def observe(row, players, seats, active):
        nonlocal start
        kind = row["type"]
        if activity and kind == "GAME_STARTED":
            for seat in seats.values():
                seat["activity"] = {
                    "castsByZone": Counter(),
                    "landsByZone": Counter(),
                    "byCommanderName": {name: {"attacks": 0, "activations": 0, "triggers": 0}
                                        for name in seat["commanders"]},
                }
            return
        if kind == "ZONE_CHANGE":
            card = number(row["card"]["id"])
            if activity:
                entries.pop(card, None)
            if row.get("to", {}).get("zone") == "Battlefield":
                battlefield[card] = {pid: seat["turnsBegun"] for pid, seat in seats.items()}
                if activity:
                    entries[card] = row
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
            entries.clear()
            for hits in damage.values():
                hits.clear()
            if start is None:
                start = active
            lands = plays[active]["landsByOwnTurn"]
            if len(lands) < 3:
                lands.append(0)
            return
        if kind not in play_events:
            return
        if kind == "STACK_ADDED":
            if not activity and row["kind"] != "SPELL":
                return
            if row["copied"] is True:
                return
            if row["copied"] is not False:
                raise ValueError("invalid stack copy flag")
        ref = row["controller"] if kind == "CARD_DESTROYED" else row["player"]
        pid = players[number(ref["id"])]
        play = plays[pid]
        turn = number(row["turn"])
        if turn != sum(seat["turnsBegun"] for seat in seats.values()):
            raise ValueError("play on unexpected global turn")
        if activity and kind in ("ATTACKERS_DECLARED", "STACK_ADDED"):
            record_activity(row, seats[pid]["activity"])
            if kind == "ATTACKERS_DECLARED" or row["kind"] != "SPELL":
                return
        if kind == "LAND_PLAYED":
            if activity:
                # Player.playLand moves the card before firing the play event.
                entry = entries.pop(number(row["land"]["id"]), None)
                origin = None
                if entry and entry.get("turn") == turn and entry["to"].get("player") is not None:
                    if number(entry["to"]["player"]["id"]) == ref["id"]:
                        origin = entry.get("from")
                seats[pid]["activity"]["landsByZone"][origin_zone(origin)] += 1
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
        if activity:
            # A failed run before registration has no observed activity window.
            seat.setdefault("activity", None)
        seat.update(plays[seat["participantId"]])
    return game


def review(plan, paths, *, activity=False):
    schedule = build_schedule(plan)
    if plan["partition"] != "development" or plan["condition"] != "H/H":
        raise ValueError("control review requires a development H/H plan")
    slots = [s for s in schedule["slots"] if s["arm"] == "control"]
    by_matchup = {(s["seed"], tuple(s["seats"])): s["id"] for s in slots}
    observed = {}
    revisions = set()
    for path in paths:
        game = trace_game(path, activity=activity)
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
    version = "COMMANDER_CONTROL_ACTIVITY_V1" if activity else "COMMANDER_CONTROL_REVIEW_V1"
    return {"version": version, "planDigest": schedule["planDigest"],
            "assignedControls": len(slots), "statuses": dict(Counter(g["status"] for g in games)),
            "games": games}


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--activity", action="store_true", help="include cast origins and commander-name activity")
    parser.add_argument("plan", type=Path)
    parser.add_argument("traces", type=Path, nargs="+")
    args = parser.parse_args()
    try:
        print(json.dumps(review(load_json(args.plan), args.traces, activity=args.activity), indent=2, allow_nan=False))
    except (KeyError, TypeError, ValueError, OSError, EOFError, zlib.error) as error:
        parser.exit(2, f"{error}\n")
