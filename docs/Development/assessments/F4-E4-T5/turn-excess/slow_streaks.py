"""Review only the prefix through the first pause in each recorded ST5e.4b/c game."""
from collections import Counter
import json
from pathlib import Path
import sys

HERE = Path(__file__).resolve().parent
sys.path.insert(0, str(HERE.parents[4] / "tools/commander-benchmark"))
from progress_report import summarize
from schedule import load_json
from turn_trial_report import compare

STUDIES = ("turn-allowance-trial", "base-at-four")


def extract(root, name):
    base = name == "base-at-four"
    study = load_json(HERE.parent / (name + ".json"))
    if json.loads(json.dumps(compare(root, base_at_four=base))) != study:
        raise ValueError("trial changed")
    for game in study["games"]:
        level = game["decisionMs" if base else "turnMs"]
        launch = root / str(level) / game["slot"].split("/")[0]
        games = summarize(load_json(launch / "plan.json"), launch / "runs")["games"]
        progress, = [g["progress"] for g in games if g["id"] == game["slot"]]
        if not progress["finalSearchVerified"] or progress["progressSha256"] != game["progressSha256"]:
            raise ValueError("unverified progress")
        calls = []
        for c in progress["pickerTiming"]["calls"]:
            row = {k: c[k] for k in ("turn", "mode", "reason", "limitNanos")}
            row["balance"] = c["turnClock"]["remainingNanos"]
            calls.append(row)
        yield game["progressSha256"], calls


def first_pause(calls, base_ms):
    """Ignore clipped calls in the second count. Stop at the first observed trip."""
    slow, full = [], 0
    longest = max_full = 0
    for n, c in enumerate(calls, 1):
        if c["reason"] == "error":
            raise ValueError("device errors outside this study")
        if c["reason"] not in ("too-slow", "no-time"):
            slow, full = [], 0
            continue
        normal = base_ms * 1_000_000 * (4 if c["mode"] == "END_STEP" else 2)
        limit = c["limitNanos"]
        if limit != min(normal, c["balance"]) or limit <= 0:
            raise ValueError("unexplained slow grant")
        full += limit == normal
        slow.append(dict(call=n, turn=c["turn"], reason=c["reason"], limitNanos=limit, clipped=limit < normal))
        longest, max_full = max(longest, len(slow)), max(max_full, full)
        if len(slow) == 4:
            break
    return dict(longest=longest, maxFull=max_full, trigger=slow if len(slow) == 4 else [])


def report(records):
    output = []
    for name in STUDIES:
        for game in load_json(HERE.parent / (name + ".json"))["games"]:
            calls = records[game["progressSha256"]]
            totals = game["totals"]
            if len(calls) != totals["returns"] or Counter(c["reason"] for c in calls) != totals["reasons"]:
                raise ValueError("return sequence does not match report counts")
            base = game.get("decisionMs", 750)
            result = first_pause(calls, base)
            trigger = result["trigger"]
            if bool(trigger) != bool(totals["pauseSkips"]):
                raise ValueError("expected an observed pause window for each trip in these games")
            if trigger:
                last = trigger[-1]
                following = calls[last["call"]:]
                result["nextTurn"] = following[0]["turn"] if following else None
                if following and result["nextTurn"] < last["turn"] + 3:
                    raise ValueError("search during first pause")
            output.append(dict(study=name, slot=game["slot"], baseMs=base, turnMs=game["turnMs"],
                               pauseSkips=totals["pauseSkips"], **result))
    return output


if __name__ == "__main__":
    if len(sys.argv) == 1:
        data = report(load_json(HERE / "streak-calls.json"))
    else:
        data = {key: calls for name, root in zip(STUDIES, sys.argv[1:], strict=True)
                for key, calls in extract(Path(root), name)}
        report(data)
    print(json.dumps(data, indent=2))
