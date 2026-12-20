"""Describe personal turns and combat pressure in single-game Commander traces."""
import argparse
import hashlib
import json
from pathlib import Path
import zlib

from schedule import digest, history_stream, unique_fields


def number(value):
    if type(value) is not int or value < 0:
        raise ValueError("expected a nonnegative integer identifier or count")
    return value


def participants(header):
    if (header["type"] != "RUN_STARTED" or header["streamKind"] != "FULL_GAME_TRACE"
            or header["eventIndexMode"] != "CONTIGUOUS" or header["gameType"] != "Commander"
            or header["runMode"] != "GAMES" or number(header["requestedGames"]) != 1):
        raise ValueError("expected one full Commander game")
    seats = {}
    for entry in header["participants"]:
        pid = number(entry["participantId"])
        commanders = [card["name"] for card in entry["deck"]["Commander"]]
        if pid in seats or not commanders:
            raise ValueError("duplicate participant or missing commander")
        seats[pid] = {"participantId": pid, "deckSha256": digest(entry["deck"]), "commanders": commanders,
                      "aiProfile": entry["aiProfile"], "turnsBegun": 0, "turnsEnded": 0,
                      "firstCombatDamageTaken": None, "loss": None}
    if len(seats) != 4:
        raise ValueError("expected four Commander participants")
    return seats


def snapshot(turn, seat):
    return {"globalTurn": turn, "turnsBegun": seat["turnsBegun"], "turnsEnded": seat["turnsEnded"]}


def summarize(path, *, observe=None):
    return _read_trace(path, observe, opening_only=False)


def read_opening(path, *, observe):
    """Read through the first TURN_BEGAN. No status or game outcome is inferred."""
    return _read_trace(path, observe, opening_only=True)


def _read_trace(path, observe, *, opening_only):
    sha = hashlib.sha256()
    with history_stream(path) as stream:
        def rows():
            for line in stream:
                sha.update(line)
                row = json.loads(line, object_pairs_hook=unique_fields)
                if not isinstance(row, dict):
                    raise ValueError("expected a trace object")
                yield row

        events = rows()
        header = next(events, {})
        seats = participants(header)
        players = {}
        turn = 0
        ended = False
        active = first_loss = outcome = status = terminal = None

        def participant(event):
            player = number(event["player"]["id"])
            if player not in players:
                raise ValueError("unregistered player")
            return players[player]

        for index, row in enumerate(events, 1):
            kind = row["type"]
            if terminal is not None:
                raise ValueError("events after RUN_FINISHED")
            if kind == "RUN_FINISHED":
                terminal = row
                continue
            if status is not None or number(row["game"]) != 1 or number(row["eventIndex"]) != index:
                raise ValueError("out-of-order game event")
            if kind == "GAME_STARTED":
                if players:
                    raise ValueError("repeated game start")
                for ref in row["players"]:
                    player = number(ref["player"]["id"])
                    pid = number(ref["participantId"])
                    if pid not in seats or player in players or pid in players.values():
                        raise ValueError("ambiguous player registration")
                    players[player] = pid
                if len(players) != 4:
                    raise ValueError("incomplete player registration")
            elif kind == "TURN_BEGAN":
                active = participant(row)
                if (outcome is not None or (turn and not ended) or number(row["turn"]) != turn + 1
                        or seats[active]["loss"] is not None):
                    raise ValueError("unexpected turn or eliminated owner")
                ended = False
                turn += 1
                seats[active]["turnsBegun"] += 1
            elif kind == "TURN_ENDED":
                if outcome is not None or active is None or number(row["turn"]) != turn:
                    raise ValueError("unmatched turn end")
                # PhaseHandler emits TURN_ENDED on every cleanup, including repeats.
                if not ended:
                    seats[active]["turnsEnded"] += 1
                    ended = True
            elif kind == "PLAYER_LOST" or (kind == "PLAYER_DAMAGED" and row["combat"] is True):
                pid = participant(row)
                seat = seats[pid]
                if outcome is not None or number(row["turn"]) != turn or seat["loss"] is not None:
                    raise ValueError("unexpected damage or loss event")
                if kind == "PLAYER_LOST":
                    seat["loss"] = dict(snapshot(turn, seat), reason=row.get("lossReason"))
                    if first_loss is None:
                        first_loss = {"globalTurn": turn, "participantId": pid,
                                      "turnsBegun": [s["turnsBegun"] for s in seats.values()],
                                      "turnsEnded": [s["turnsEnded"] for s in seats.values()]}
                elif number(row["amount"]) > 0 and seat["firstCombatDamageTaken"] is None:
                    seat["firstCombatDamageTaken"] = snapshot(turn, seat)
            elif kind == "GAME_OUTCOME":
                if outcome is not None:
                    raise ValueError("repeated game outcome")
                outcome = row
            elif kind == "GAME_EXECUTION_FINISHED":
                status = row["status"]
            if observe is not None:
                observe(row, players, seats, active)
            if opening_only and kind == "TURN_BEGAN":
                return {"openingSha256": sha.hexdigest(), "seed": header.get("seed"),
                        "pilotMode": header["pilotMode"], "engineRevision": header["engineRevision"],
                        "seats": list(seats.values()), "startingParticipantId": active}

    if opening_only:
        raise ValueError("opening missing first turn")

    counts = {"NORMAL": "gamesNormal", "TIMEOUT": "gamesTimedOut", "EXCEPTION": "gamesFailed"}
    if (status not in counts or terminal is None or terminal["status"] != status
            or number(terminal["gamesAttempted"]) != 1
            or any(number(terminal[key]) != int(key == counts[status]) for key in counts.values())):
        raise ValueError("incomplete or inconsistent execution status")
    # Forge can force a draw on timeout. Keep observed events but never score that outcome.
    winner = draw = None
    if status == "NORMAL":
        if not players or outcome is None or number(outcome["lastTurnNumber"]) != turn:
            raise ValueError("missing or inconsistent game outcome")
        draw = outcome["draw"]
        if type(draw) is not bool or len(outcome["winners"]) != (0 if draw else 1):
            raise ValueError("expected a draw or one winner")
        if not draw:
            ref = outcome["winners"][0]
            winner = participant(ref)
            if winner != number(ref["participantId"]) or seats[winner]["loss"] is not None:
                raise ValueError("inconsistent winner identity")
    return {"traceSha256": sha.hexdigest(), "seed": header.get("seed"), "pilotMode": header["pilotMode"],
            "engineRevision": header["engineRevision"], "status": status, "observedGlobalTurns": turn,
            "firstLoss": first_loss, "winnerParticipantId": winner, "draw": draw, "seats": list(seats.values())}


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("traces", type=Path, nargs="+")
    args = parser.parse_args()
    try:
        print(json.dumps({"version": "COMMANDER_TURNS_V1", "games": [summarize(p) for p in args.traces]},
                         allow_nan=False, indent=2))
    except (KeyError, TypeError, ValueError, OSError, EOFError, zlib.error) as error:
        parser.exit(2, f"{error}\n")
