"""ST73a. Recover complete intervals with no picker activity from verified workload90 data."""
from collections import Counter
import hashlib
import json
from pathlib import Path
import sys

HERE = Path(__file__).resolve().parent
sys.path.insert(0, str(HERE.parents[4] / "tools/commander-benchmark"))
from progress_report import summarize
from schedule import load_json


def outside(before, after):
    """The opener owns the turn. Timing arrays and skip reasons drain at the following snapshot."""
    if before["kind"] != "TURN_BEGAN" or not (
            (after["kind"] == "TURN_BEGAN" and after["turn"] == before["turn"] + 1)
            or after["kind"] == "MATCH_END"):
        raise ValueError("need consecutive verified turn boundaries")
    prior = {a["seat"]: a for a in before["activity"]}
    current = {a["seat"]: a for a in after["activity"]}
    if prior.keys() != current.keys() or set(prior) != {1, 2, 3, 4}:
        raise ValueError("missing seat")
    calls = []
    skips, attacks = Counter(), Counter()
    for seat in sorted(prior):
        start, finish = prior[seat], current[seat]
        a, b = start["search"], finish["search"]
        if (a["started"] != a["returned"] or a["started"] != b["started"]
                or a["returned"] != b["returned"] or finish["pickerCalls"]
                or a["rollouts"] != b["rollouts"]):
            return None
        calls.append(finish["priorityCalls"] - start["priorityCalls"])
        reasons = finish["availability"]["prioritySkips"]
        if sum(reasons.values()) != calls[-1] or finish["availability"]["returns"]:
            raise ValueError("unaccounted priority activity")
        skips.update(reasons)
        attacks.update(finish["availability"]["attackSkips"])
    elapsed = after["elapsedNanos"] - before["elapsedNanos"]
    write = after["priorWriteNanos"] - before["priorWriteNanos"]
    if not 0 <= write <= elapsed:
        raise ValueError("invalid progress write interval")
    return dict(turn=before["turn"], activeSeat=before["seat"], elapsedNanos=elapsed,
                progressWriteNanos=write, priorityCallsBySeat=calls,
                prioritySkips=dict(sorted(skips.items())), attackSkips=dict(sorted(attacks.items())))


def audit(root):
    source = load_json(HERE.parents[1] / "F4-E4-T5/workload.json")
    run, = (r for r in source["runs"] if r["policy"] == "workload90")
    slot = source["slot"]["id"]
    report = summarize(load_json(root / "plan.json"), root / "runs")
    game, = (g for g in report["games"] if g["id"] == slot)
    progress = game["progress"]
    if (report["planDigest"] != run["planDigest"] or game["status"] != "NORMAL"
            or not progress["finalSearchVerified"] or progress["partialTailBytes"]
            or progress["progressSha256"] != run["progressSha256"]
            or progress["pickerTiming"]["turnClock"] != run["clock"]):
        raise ValueError("not the verified workload90 slot")
    directory = root / "runs" / run["planDigest"] / slot
    raw = (directory / "progress.jsonl").read_bytes()
    if (hashlib.sha256(raw).hexdigest() != run["progressSha256"]
            or hashlib.sha256((directory / "attempt.json").read_bytes()).hexdigest() != run["attemptSha256"]):
        raise ValueError("source differs from archived assessment")
    rows = [json.loads(line) for line in raw.splitlines()]
    turns = [result for a, b in zip(rows, rows[1:]) if (result := outside(a, b)) is not None]
    selected = [t for t in turns if t["turn"] in (31, 32, 33, 35)]
    previous = {t["turn"]: (t["activeSeat"], t["outsidePickerNanos"])
                for t in run["largestOutsidePickerIntervals"] if not t["pickerNanos"]}
    if len(selected) != 4 or any(previous[t["turn"]] != (t["activeSeat"], t["elapsedNanos"]) for t in selected):
        raise ValueError("selected intervals do not reconcile")
    return dict(slot=slot, planDigest=run["planDigest"], progressSha256=run["progressSha256"],
                verifiedTurns=progress["turnsObserved"], noPickerIntervals=len(turns),
                noPickerNanos=sum(t["elapsedNanos"] for t in turns),
                selectedNanos=sum(t["elapsedNanos"] for t in selected),
                selectedWriteNanos=sum(t["progressWriteNanos"] for t in selected),
                selectedCalls=sum(sum(t["priorityCallsBySeat"]) for t in selected), selected=selected)


if __name__ == "__main__":
    print(json.dumps(audit(Path(sys.argv[1])), indent=2))
