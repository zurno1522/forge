"""ST73t. Attribute a verified Commander game's controller time to individual priority calls."""
from collections import Counter
from hashlib import sha256
import json
from pathlib import Path
import sys

from diagnostic import pair, load_json
from verify_operations import verify_slot
from wait_cost import priority_calls, totals


def bound_calls(folder, hashes):
    """Require the child's two closed bindings and the independently reviewed inputs."""
    edges = (folder / "edges.txt").read_bytes()
    binding = (folder / "edges.sha256").read_bytes()
    waits = (folder / "waits.txt").read_bytes()
    digest = sha256(waits).hexdigest()
    expected = f"{sha256(binding).hexdigest()} {digest}\n".encode()
    if (binding != (" ".join(hashes) + "\n").encode() or sha256(edges).hexdigest() != hashes[2]
            or not waits.endswith(b"\n") or (folder / "waits.sha256").read_bytes() != expected):
        raise ValueError("incomplete or foreign worker export")
    return digest, priority_calls(edges, waits.decode().splitlines())


def distribution(calls):
    """Nearest rank, including calls with no worker."""
    values = sorted(c["priorityNanos"] for c in calls)
    return dict(calls=len(calls), totalNanos=sum(values),
                medianNanos=values[(len(values)-1)//2] if values else None,
                p95Nanos=values[(95*len(values)-1)//100] if values else None,
                maxNanos=values[-1] if values else None)


def describe(calls):
    other = Counter()
    for call in calls:
        other.update(call["otherNanos"])
    return dict(totals(calls), priority=distribution(calls), otherNanos=other,
                withoutWorker=distribution([c for c in calls if not c["evaluations"]]),
                withWorker=distribution([c for c in calls if c["evaluations"]]),
                longest=max(calls, key=lambda c: c["priorityNanos"], default=None))


def breakdown(turns, calls):
    counts, durations, land = Counter(), Counter(), Counter()
    for call in calls:
        key = call["turn"], call["seat"]
        land[call["turn"]] += call["otherNanos"]["land"]
        counts[key] += 1
        durations[key] += call["priorityNanos"]
    quiet = set()
    for turn in turns:
        number = turn["turn"]
        if land[number] != turn["landWithinPriority"]:
            raise ValueError("land duration differs from verified turn")
        if turn["noPicker"]:
            quiet.add(number)
        for seat in range(1, 5):
            key = number, seat
            if (counts.pop(key, 0) != turn["calls"][seat-1]
                    or durations.pop(key, 0) != turn["priorityNanosBySeat"][seat-1]):
                raise ValueError("worker observations disagree with turn or seat")
    if counts:
        raise ValueError("worker observations outside verified turns")
    subset = [c for c in calls if c["turn"] in quiet]
    by_turn = {}
    for call in subset:
        by_turn.setdefault(call["turn"], Counter()).update(call["otherNanos"])
    busiest = sorted(by_turn, key=lambda t: -sum(by_turn[t].values()))[:5]
    return dict(allTurns=describe(calls), noPicker=describe(subset),
                topNoPickerTurnsByOtherNanos=[dict(turn=t, otherNanos=by_turn[t]) for t in busiest],
                noPickerBySeat={i: describe([c for c in subset if c["seat"] == i]) for i in range(1, 5)})


def review(root, preflight):
    key = "20/2/candidate"
    report = pair(root, key, preflight)
    game = report["capture"]
    source = verify_slot(root / "capture", key)
    folder = root / "capture/runs" / game["planDigest"] / key
    hashes = [game[k] for k in ("childSha256", "progressSha256", "edgesSha256")]
    digest, calls = bound_calls(folder, hashes)
    return dict(report, slot=key, waitsSha256=digest, workers=breakdown(source["turns"], calls))


if __name__ == "__main__":
    print(json.dumps(review(Path(sys.argv[1]), load_json(Path(sys.argv[2]))), indent=2))
