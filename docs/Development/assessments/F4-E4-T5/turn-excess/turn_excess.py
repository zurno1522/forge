"""Reconcile the ST5e.3 V11 decision limits and seat-turn balances offline."""
from collections import Counter
import json
from pathlib import Path
import sys

HERE = Path(__file__).resolve().parent
sys.path.insert(0, str(HERE.parents[4] / "tools/commander-benchmark"))
from budget_trial_report import compare
from operation_timing import PAIRS
from progress_report import summarize
from schedule import load_json
from turn_clock import MINIMUM_NANOS


def extract(root, trial):
    # Round-count keys are integers in memory and strings in the published JSON.
    if json.loads(json.dumps(compare(root, trial["slot"]["id"]))) != trial:
        raise ValueError("different trial inputs or outcomes")
    rows = {}
    for ms, arm in trial["arms"].items():
        plan = load_json(root / ms / "plan.json")
        game, = [g for g in summarize(plan, root / ms / "runs")["games"] if g["id"] == trial["slot"]["id"]]
        p = game["progress"]
        ops = p["pickerTiming"]["operations"]
        if (p["progressSha256"] != arm["progressSha256"] or not p["finalSearchVerified"]
                or ops["truncatedCalls"] or ops["excludedAttempts"] or ops["interruptedCalls"]):
            raise ValueError("incomplete or changed operations")
        rows[ms] = dict(progressSha256=p["progressSha256"], crossings=ops["crossings"])
    return rows


def attribute(calls, crossings):
    marked = {x["call"]: x for x in crossings}
    if len(marked) != len(crossings):
        raise ValueError("duplicate crossing")
    spent, prior_excess = Counter(), Counter()
    times = {"picker": Counter(), "turn": Counter()}
    later, low = [], []
    for n, call in enumerate(calls, 1):
        clock = call["turnClock"]
        key = call["seat"], call["turn"]
        left, charge = clock["remainingNanos"], clock["chargedNanos"]
        limit = call["limitNanos"]
        if (not 0 < limit <= left or charge != clock["elapsedNanos"]
                or spent[key] + left != clock["turnBudgetNanos"]):
            raise ValueError("broken seat-turn accounting")
        if spent[key]:
            later.append(dict(call=n, turn=key[1], balance=left, priorExcess=prior_excess[key],
                              priorWithinGrant=spent[key] - prior_excess[key], comparison=call["comparison"]))
        if left < MINIMUM_NANOS:
            low.append(dict(call=n, comparison=call["comparison"], charge=charge,
                            excess=max(0, charge - left)))
        x = marked.pop(n, None)
        if x:
            site = x["stopSite"]
            if (x["seat"] != key[0] or x["turn"] != key[1] or x["route"] != call["disposition"]["route"]
                    or x["limitNanos"] != limit or call["stops"] != [site]
                    or site not in PAIRS or PAIRS[site] != x["previousSite"]
                    or not 0 <= x["startNanos"] <= limit < x["endNanos"] <= charge):
                raise ValueError("unmatched or incomplete operation boundary")
        elif call["stops"]:
            raise ValueError("missing crossing")
        for name, cutoff in (("picker", limit), ("turn", left)):
            excess = max(0, charge - cutoff)
            if not excess:
                continue
            if x:
                inside = max(0, x["endNanos"] - cutoff)
                if inside:
                    times[name][site] += inside
                times[name]["afterCheck"] += excess - inside
            else:
                times[name]["outsideRecordedCrossing"] += excess
        prior_excess[key] += max(0, charge - limit)
        spent[key] += charge
    if marked:
        raise ValueError("foreign crossing")
    return dict(excessNanos=times, later=later, belowMinimum=low)


def review(trial, evidence):
    result = {}
    for ms, arm in trial["arms"].items():
        if arm["progressSha256"] != evidence[ms]["progressSha256"]:
            raise ValueError("foreign progress")
        rows = attribute(arm["calls"], evidence[ms]["crossings"])
        budget = arm["clock"]["turnBudgetNanos"]
        turns = Counter()
        picker = []
        for c in arm["calls"]:
            charge = c["turnClock"]["chargedNanos"]
            turns[c["seat"], c["turn"]] += charge
            picker.append(charge - c["limitNanos"])
        for name, values, field in (("turn", [v - budget for v in turns.values()], "pastTurnBudgetNanos"),
                                    ("picker", picker, "pastHardLimitNanos")):
            late = [v for v in values if v > 0]
            observed = arm["clock"][field]
            if (len(late) != observed["observed"] or max(late, default=None) != observed["maximum"]
                    or sum(late) != sum(rows["excessNanos"][name].values())):
                raise ValueError("excess differs from clock totals")
        result[ms] = rows
    return result


if __name__ == "__main__":
    trial = load_json(HERE.parent / "decision-budget-trial.json")
    if len(sys.argv) == 2:
        records = extract(Path(sys.argv[1]), trial)
        review(trial, records)
        print(json.dumps(records, indent=2))
    else:
        print(json.dumps(review(trial, load_json(HERE / "crossings.json")), indent=2))
