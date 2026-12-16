"""Map parent-verified Commander starts and outcomes to the scheduled decklists."""
import argparse
from collections import Counter
import json
from pathlib import Path

from report import parent_attempts
from schedule import build_schedule, digest, load_json


def deck_labels(plan, inspection):
    # Inspection seats are only the initial order. The schedule owns each game's seats.
    by_id = {}
    for participant in inspection["participants"]:
        deck = participant["deck"]
        key = digest(deck)
        if key not in plan["decks"] or key in by_id:
            raise ValueError("foreign or duplicate inspected deck")
        commanders = [card["name"] for card in deck["Commander"]]
        if not commanders or any(not isinstance(name, str) or not name for name in commanders):
            raise ValueError("missing commander identity")
        by_id[key] = commanders
    if len(by_id) != 4:
        raise ValueError("expected all four inspected decks")
    return {label: {"deckSha256": key, "commanders": by_id[key]}
            for label, key in zip("ABCD", plan["decks"])}


def summarize(plan, runs, inspection):
    schedule = build_schedule(plan)
    decks = deck_labels(plan, inspection)
    labels = {deck["deckSha256"]: label for label, deck in decks.items()}
    attempts = parent_attempts(schedule, runs)
    arms = {}
    for arm in ("control", "candidate"):
        games = []
        statuses = Counter()
        counts = {label: dict(starts=0, wins=0, winsWhenStarting=0, unknownWhenStarting=0)
                  for label in decks}
        for slot in schedule["slots"]:
            if slot["arm"] != arm:
                continue
            seats = [labels[key] for key in slot["seats"]]
            receipt = attempts.get(slot["id"])
            row = receipt["result"] if receipt else {}
            status = row.get("status", "MISSING_RECEIPT")
            statuses[status] += 1
            start = row.get("startingSeat")
            winner = row.get("winnerSeat")
            first = seats[start - 1] if start is not None else None
            won = seats[winner - 1] if winner is not None else None
            if first is not None:
                counts[first]["starts"] += 1
                if status != "NORMAL":
                    counts[first]["unknownWhenStarting"] += 1
            if won is not None:
                counts[won]["wins"] += 1
                if won == first:
                    counts[won]["winsWhenStarting"] += 1
            games.append({"id": slot["id"], "seed": slot["seed"], "seats": seats,
                          "status": status, "startingSeat": start, "startingDeck": first,
                          "outcome": row.get("outcome"), "winnerSeat": winner, "winningDeck": won})
        arms[arm] = {"assigned": len(games), "verifiedGames": statuses["NORMAL"],
                     "draws": sum(g["outcome"] == "DRAW" for g in games),
                     "unknownStarts": sum(g["startingDeck"] is None for g in games),
                     "statuses": dict(statuses), "byDeck": counts, "games": games}
    return {"version": "COMMANDER_ROTATIONS_V1", "planDigest": schedule["planDigest"],
            "partition": plan["partition"], "condition": plan["condition"], "decks": decks, "arms": arms}


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("plan", type=Path)
    parser.add_argument("runs", type=Path)
    parser.add_argument("inspection", type=Path)
    args = parser.parse_args()
    try:
        print(json.dumps(summarize(load_json(args.plan), args.runs, load_json(args.inspection)), indent=2))
    except (KeyError, TypeError, OSError, ValueError) as error:
        parser.exit(2, f"{error}\n")


if __name__ == "__main__":
    main()
