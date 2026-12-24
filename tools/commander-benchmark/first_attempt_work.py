"""Measure admitted simulated priority calls in staged first attempts only."""
from collections import Counter, defaultdict

from resource_report import distribution


def summarize(calls):
    admissions = Counter()
    statuses = Counter()
    by_work = defaultdict(list)
    overrun = []
    refused = 0
    for call in calls:
        data = call["stages"]
        if data is None:
            continue
        statuses[call["firstStatus"]] += 1
        # playOut and playOutResponding check immediately before each chooser
        # invocation. A late check throws before the simulated player chooses.
        late = bool(data["lateByNanos"])
        depth = data["checks"] - int(late)
        admissions[depth] += 1
        by_work[depth].append(call["firstNanos"])
        if late and not depth:
            refused += 1
        elapsed = data["startOffsetNanos"] + call["firstNanos"]
        if call["limitNanos"] is not None and elapsed > call["limitNanos"]:
            overrun.append(elapsed - call["limitNanos"])
    return {"returns": len(calls), "withoutFirstAttempt": len(calls) - sum(statuses.values()),
            "firstStatuses": dict(statuses), "refusedAtFirstCheck": refused,
            "admittedFollowUps": dict(sorted(admissions.items())),
            "firstNanosByAdmissions": {depth: distribution(times) for depth, times in sorted(by_work.items())},
            "pastLimitNanos": distribution(overrun), "totalPastLimitNanos": sum(overrun)}


def group(games, boundary):
    calls = [call for rows in games.values() for call in rows]
    windows = defaultdict(list)
    categories = defaultdict(list)
    for call in calls:
        if call["gate"] == "TIME":
            category = "elapsed" if call["remainingNanos"] < 0 else "projected"
        else:
            category = "admitted" if call["gate"] == "ALLOWED" else "other"
        categories[category].append(call)
        window = "before" if call["turn"] < boundary else "fromTurn"
        windows[window, call["mode"], category].append(call)
    return {"games": len(games), "totals": summarize(calls),
            "byGate": {key: summarize(rows) for key, rows in sorted(categories.items())},
            "byWindowModeGate": {"/".join(key): summarize(rows) for key, rows in sorted(windows.items())}}
