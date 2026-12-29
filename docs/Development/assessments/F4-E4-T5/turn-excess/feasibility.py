"""Retain earlier unbounded charges when screening two possible turn allowances."""
from collections import Counter
from hashlib import sha256
import json
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
SECOND = 1_000_000_000
DECISION = 1_500_000_000


def fits(row, prior, allowance):
    """The projected admission and both actual scored endpoints must fit, including equality."""
    available = min(DECISION, max(0, allowance - prior))
    return (row["firstScored"] and row["secondScored"]
            and max(row["projected"], row["secondEnd"]) <= available)


def screen(games, eligible):
    rows = {(r["slot"], r["call"]): r for r in eligible}
    if len(rows) != len(eligible):
        raise ValueError("duplicate timing")
    results = []
    for game in games:
        slot = game["slot"]["id"]
        prior = Counter()
        for n, call in enumerate(game["calls"], 1):
            turn = call["turn"]
            spent = prior[turn]
            prior[turn] += call["elapsed"]
            if call["route"] != "MAIN" or call["candidates"] != 2:
                continue
            row = rows.pop((slot, n), None)
            if (not row or row["turn"] != turn or row["remaining"] != max(0, 2 * SECOND - spent)
                    or row["projected"] != row["check"] + row["firstEnd"] - row["setup"]
                    or not 0 <= row["setup"] <= row["firstEnd"] <= row["check"] <= row["secondEnd"] <= call["elapsed"]
                    or row["secondEnd"] != call["firstPass"]
                    or (row["firstScored"] and row["secondScored"]) != (call["firstPair"] is not None)):
                raise ValueError("unmatched first round or prior charge")
            results.append(dict(slot=slot, call=n, turn=turn, prior=spent,
                                two=fits(row, spent, 2 * SECOND), three=fits(row, spent, 3 * SECOND),
                                fresh=fits(row, 0, DECISION)))
    if rows:
        raise ValueError("extra timing")
    return results


def report():
    game_data = (ROOT / "workload-seats.json").read_bytes()
    data = json.loads(game_data)
    pairs = json.loads((ROOT / "first-pair-timing.json").read_text())
    if (pairs["sourcePlan"] != data["planDigest"]
            or pairs["workloadSeatsSha256"] != sha256(game_data).hexdigest()
            or len(data["games"]) != 4 or len(pairs["eligible"]) != 21
            or any(not g["verifiedFinal"] or g["result"]["status"] != "NORMAL" for g in data["games"])):
        raise ValueError("different workload")
    calls = screen(data["games"], pairs["eligible"])
    live = json.loads((ROOT / "decision-budget-trial.json").read_text())["arms"]["750"]["calls"]
    clipped = [i for i, c in enumerate(live, 1)
               if c["limitNanos"] < 2 * c["budgetNanos"] and c["turnClock"]["chargedNanos"] >= c["limitNanos"]]
    return dict(calls=calls, exhaustedClipped=clipped,
                totals={k: sum(x[k] for x in calls) for k in ("two", "three", "fresh")})


if __name__ == "__main__":
    print(json.dumps(report(), indent=2))
