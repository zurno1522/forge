"""Reconcile action boundaries with verified progress and the fixed V1 fixture."""
from collections import Counter
from itertools import groupby
import json
from pathlib import Path
import sys

from accounting import Boundary, Turn, account, PHASES
sys.path.insert(0, str(Path(__file__).resolve().parents[5] / "tools/commander-benchmark"))
from progress_report import read_progress


def read_closed(path):
    data = path.read_bytes()
    if not data.endswith(b"\n"):
        raise ValueError(f"incomplete file {path.name}")
    return data.decode("utf-8").splitlines()


def fixed_progress(folder):
    path = folder / "progress.jsonl"
    rows = [json.loads(line) for line in read_closed(path)]
    if len(rows) != 3:
        raise ValueError("expected three complete progress snapshots")
    name, game, thread = rows[0]["id"].split("/", 2)
    if name != folder.name or not game.isdecimal() or not thread.isdecimal():
        raise ValueError("foreign progress identity")
    slot = dict(id=rows[0]["id"], policies=["H"] * 4)
    checked = read_progress(path, "fixed", slot, 2)
    if (checked["turnsObserved"] != 2 or checked["lastSnapshot"]["kind"] != "MATCH_END"
            or checked["lastSnapshot"]["version"] != "COMMANDER_PROGRESS_V1" or rows[1]["seat"] != 3):
        raise ValueError("expected fixed turn and next opening")
    return rows


def reconcile(lines, rows, limit, *, fixture=None):
    if not lines:
        raise ValueError("missing capture header")
    tag, game, thread, count, planner, fallback = lines[0].split()
    if (tag != "CAPTURE" or not game.isdecimal() or int(game) <= 0 or int(thread) <= 0
            or not 0 < int(count) == len(lines) - 1 <= limit or int(planner) < 0 or int(fallback) < 0):
        raise ValueError("invalid capture header")
    if fixture and rows[0]["id"] != f"{fixture.name}/{game}/{thread}":
        raise ValueError("foreign capture identity")
    edges = []
    for line in lines[1:]:
        number, sequence, nanos, kind, name, seat = line.split()
        edges.append(Boundary(Turn(game, int(number), int(thread)), int(sequence), int(nanos),
                              kind, "" if name == "-" else name, int(seat)))
    turns = []
    phases = []
    groups = groupby(edges, key=lambda e: e.owner.number)
    for first, last, (number, events) in zip(rows[:-1], rows[1:], groups, strict=True):
        if first["turn"] != number:
            raise ValueError("unexpected capture turn")
        calls = Counter({a["seat"]: a["priorityCalls"] for a in last["activity"]})
        calls.subtract({a["seat"]: a["priorityCalls"] for a in first["activity"]})
        priorities = [calls[seat] for seat in range(1, 5)]
        events = list(events)
        result = account(Turn(game, number, int(thread)), first["elapsedNanos"],
                         last["elapsedNanos"], priorities, events)
        for previous, edge in zip(events, events[1:]):
            if ((edge.kind, edge.name) == ("enter", "priority")
                    and (previous.kind, previous.name) != ("exit", "state")):
                raise ValueError("missing state check before priority")
        phases.extend(name for name, _ in result["phases"][1:])
        result["turn"] = number
        result["activeSeat"] = first["seat"]
        result["calls"] = priorities
        result["entries"] = dict(Counter(e.name for e in events if e.kind == "enter"))
        result["writeNanos"] = last["priorWriteNanos"] - first["priorWriteNanos"]
        result["elapsedNanos"] = last["elapsedNanos"] - first["elapsedNanos"]
        turns.append(result)
    if fixture:
        observed = read_closed(fixture / "outcome.txt")
        if phases != [item for item in observed if item in PHASES]:
            raise ValueError("phase sequence disagrees with original observer")
    return dict(boundaries=len(edges), planner=int(planner), fallback=int(fallback), turns=turns)


def verify(folder):
    result = reconcile(read_closed(folder / "edges.txt"), fixed_progress(folder), 8192, fixture=folder)
    turns = result.pop("turns")
    counts = turns[0]["entries"]
    if (counts.get("attack") != 1 or counts.get("block") != 1 or counts.get("play") != 2
            or counts.get("stack") != 2 or not counts.get("land") or not counts.get("state")
            or result["planner"] + result["fallback"] == 0 or turns[1]["entries"]):
        raise ValueError("fixed actions did not run")
    return dict(result, turn=turns[0], nextOpening=turns[1])


if __name__ == "__main__":
    print(json.dumps(verify(Path(sys.argv[1])), indent=2))
