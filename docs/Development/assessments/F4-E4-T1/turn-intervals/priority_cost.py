"""ST73o. Priority calls on verified turns with no original picker activity."""
from collections import defaultdict
from hashlib import sha256
from math import ceil
from pathlib import Path
import json
import sys

from verify_operations import verify_slot
from outside import load_json


def calls_by_turn(lines, turns):
    """The input already passed reconcile. Count nested land work exactly once."""
    grouped = defaultdict(list)
    current = None
    phase = None
    for line in lines:
        number, ordinal, nanos, kind, name, seat = line.split()
        number, nanos, seat = int(number), int(nanos), int(seat)
        if kind == "start":
            phase = None
        elif kind == "phase":
            phase = name
        elif kind == "enter" and name == "priority":
            if current or not phase or not 1 <= seat <= 4:
                raise ValueError("unexpected priority opening")
            current = (number, int(ordinal), phase, seat, nanos)
        elif kind == "exit" and name == "priority":
            if not current or (current[0], current[2], current[3]) != (number, phase, seat) or nanos < current[4]:
                raise ValueError("unexpected priority close")
            grouped[number].append(dict(turn=number, ordinal=current[1], phase=phase, seat=seat,
                                        nanos=nanos - current[4]))
            current = None
    if current or not grouped.keys() <= {t["turn"] for t in turns}:
        raise ValueError("incomplete or extra priority calls")
    result = []
    for turn in turns:
        calls = grouped[turn["turn"]]
        counts = [0] * 4
        durations = [0] * 4
        for c in calls:
            counts[c["seat"] - 1] += 1
            durations[c["seat"] - 1] += c["nanos"]
        if counts != turn["calls"] or durations != turn["priorityNanosBySeat"]:
            raise ValueError("priority counts or seat time differ")
        if turn["noPicker"]:
            result.extend(calls)
    return result


def distribution(calls):
    values = sorted(c["nanos"] for c in calls)
    if not values:
        return dict(calls=0, nanos=0)
    return dict(calls=len(values), nanos=sum(values), p50=values[ceil(len(values) * .50) - 1],
                p95=values[ceil(len(values) * .95) - 1], maximum=values[-1],
                topTenNanos=sum(values[-10:]), atLeast100ms=sum(t >= 100_000_000 for t in values),
                atLeast100msNanos=sum(t for t in values if t >= 100_000_000))


def summarize(calls):
    def group(key):
        return {str(k): distribution([c for c in calls if c[key] == k])
                for k in sorted({c[key] for c in calls})}
    return dict(total=distribution(calls), bySeat=group("seat"), byPhase=group("phase"),
                longest=sorted(calls, key=lambda c: -c["nanos"])[:10])


def verified_calls(root, prior):
    captured = prior["capture"]
    key = captured["result"]["id"]
    checked = verify_slot(root, key)
    path = root / "runs" / checked["planDigest"] / key / "edges.txt"
    edges = path.read_bytes()
    if checked["planDigest"] != captured["planDigest"] or sha256(edges).hexdigest() != captured["edgesSha256"]:
        raise ValueError("wrong archived capture")
    calls = calls_by_turn(edges.decode().splitlines()[1:], checked["turns"])
    if sum(c["nanos"] for c in calls) != captured["noPicker"]["activityNanos"]["priority"]:
        raise ValueError("different no-picker subset")
    return path.parent, checked["turns"], calls


def review(root, prior):
    captured = prior["capture"]
    _, _, calls = verified_calls(root, prior)
    key = captured["result"]["id"]
    longest = captured["longestNoPicker"]["turn"]
    return dict(slot=key, edgesSha256=captured["edgesSha256"], **summarize(calls),
                longestTurn=dict(turn=longest, **distribution([c for c in calls if c["turn"] == longest])))


if __name__ == "__main__":
    print(json.dumps(review(Path(sys.argv[1]), load_json(Path(sys.argv[2]))), indent=2))
