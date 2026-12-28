"""ST73z. Reconcile fixed controller-thread CPU clocks with previously verified turn edges."""
from collections import Counter
from hashlib import sha256
from itertools import groupby
from pathlib import Path
import sys

from accounting import Boundary, Turn, account
from toggle_check import smoke
from verify_capture import read_closed, verify


def partition(edges, cost, samples, turns):
    tag, edge_digest, cost_digest, start, end, compile_start, compile_end = samples[0].split()
    if tag != "CPU" or edge_digest != sha256(edges).hexdigest() or cost_digest != sha256(cost).hexdigest():
        raise ValueError("foreign CPU evidence")
    start, end, compile_start, compile_end = map(int, (start, end, compile_start, compile_end))
    mode, cpu, wall = cost.split()
    if (mode != b"active" or not 0 <= start < end or not 0 < int(cpu) == end - start <= int(wall)
            or not 0 <= compile_start <= compile_end):
        raise ValueError("invalid outer CPU or compiler interval")
    header, *events = edges.decode().splitlines()
    _, game, thread, count, _, _ = header.split()
    if len(events) != int(count) or len(samples) != len(events) + 1:
        raise ValueError("missing CPU boundary")
    previous = start
    boundaries = []
    for line, sample in zip(events, samples[1:], strict=True):
        number, ordinal, _, kind, name, seat = line.split()
        turn, key, nanos = sample.split()
        now = int(nanos)
        if (turn, key) != (number, ordinal) or not previous <= now <= end:
            raise ValueError("foreign or disordered CPU boundary")
        previous = now
        owner = Turn(game, int(number), int(thread))
        boundaries.append(Boundary(owner, int(key), now, kind, "" if name == "-" else name, int(seat)))
    activity = Counter()
    land = 0
    groups = groupby(boundaries, key=lambda edge: edge.owner.number)
    for expected, (number, group) in zip(turns, groups, strict=True):
        if number != expected["turn"]:
            raise ValueError("unexpected CPU turn")
        block = list(group)
        totals = account(block[0].owner, block[0].nanos, block[-1].nanos, expected["calls"], block)
        activity.update(totals["activity"])
        land += totals["landWithinPriority"]
    # Includes setup, progress finish and the interval between turn markers.
    activity["outsideTurns"] = end - start - sum(activity.values())
    return dict(activityNanos=dict(activity), landWithinPriorityNanos=land,
                compilerStartMs=compile_start, compilerEndMs=compile_end)


def read_cpu(folder, turns):
    return partition((folder / "edges.txt").read_bytes(), (folder / "cost.txt").read_bytes(),
                     read_closed(folder / "cpu.txt"), turns)


def check(root):
    smoke(root)
    for vm in ("toggleSmoke", "waitsSmoke"):
        for position in ("first", "off", "last"):
            folder = root / vm / position
            verified = verify(folder)
            observed = read_cpu(folder, [verified["turn"], verified["nextOpening"]])
            print(vm, position, observed)


if __name__ == "__main__":
    check(Path(sys.argv[1]))
