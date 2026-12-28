"""Verify every raw fixed turn before comparing paired clocks, in nanoseconds."""
from dataclasses import asdict, dataclass
import json
from pathlib import Path
from statistics import median
import sys

from verify_capture import fixed_progress, read_closed, verify

VMS = ("studyA", "stockA", "stockB", "studyB")
SEEDS = range(-3, 12)
SINGLE = Path(__file__).parent / "capture/single"
REFERENCE = read_closed(SINGLE / "outcome.txt")


def action_sequence(folder):
    # Keep ordinal, owner turn, action and acting seat, dropping the time only.
    return [fields[:2] + fields[3:] for fields in
            (line.split() for line in read_closed(folder / "edges.txt")[1:])]


@dataclass(frozen=True)
class Row:
    vm: str
    seed: int
    order: int
    mode: str
    cpu: int
    wall: int
    native: int
    defender: int
    nextRandom: int
    calls: list
    capture: list


def read_turn(root, vm, seed, order):
    return read_position(root / vm / f"{seed}_{order}", vm, seed, order, (seed - SEEDS.start) * 2 + order + 1)


def read_position(folder, vm, seed, order, game_number):
    (cost,) = read_closed(folder / "cost.txt")
    mode, cpu, wall = cost.split()
    if (folder / "edges.txt").exists() != (mode == "active"):
        raise ValueError("unexpected or missing recording")
    progress = fixed_progress(folder)
    game = int(progress[0]["id"].split("/")[1])
    if game != game_number:
        raise ValueError("unexpected game order")
    calls = []
    for row in progress:
        activity = sorted(row["activity"], key=lambda a: a["seat"])
        if any(a["search"]["started"] for a in activity):
            raise ValueError("expected search disabled")
        calls.append([a["priorityCalls"] for a in activity])
    if calls[0] != [0] * 4 or calls[1] != calls[2]:
        raise ValueError("priority outside fixed turn")
    events = read_closed(folder / "outcome.txt")
    defender = int(next(e for e in events if e.startswith("DAMAGE ")).split()[-1])
    random = int(events[-1].split()[-1])
    expected = [f"DAMAGE Serra Angel 4 {defender}" if e.startswith("DAMAGE ") else
                f"NEXT {random}" if e.startswith("NEXT ") else e for e in REFERENCE]
    if events != expected:
        raise ValueError(f"event order or outcome changed in {folder}")
    capture = []
    if mode == "active":
        result = verify(folder)
        if action_sequence(folder) != action_sequence(SINGLE):
            raise ValueError("action sequence changed")
        capture = [result[key] for key in ("boundaries", "planner", "fallback")]
    return Row(vm, seed, order, mode, int(cpu), int(wall), progress[-1]["elapsedNanos"],
               defender, random, calls[1], capture)


def index_rows(rows, vms, *, always_active=False):
    index = {}
    outcomes = {}
    for r in rows:
        key = r.vm, r.seed, r.order
        if key in index or r.vm not in vms or r.seed not in SEEDS or r.order not in (0, 1):
            raise ValueError(f"unexpected or duplicate position {key}")
        active = always_active or (bool((r.seed + r.order) % 2) != r.vm.endswith("B"))
        mode = "stock" if r.vm.startswith("stock") else "active" if active else "dormant"
        if r.mode != mode or r.capture != ([232, 8, 2] if mode == "active" else []):
            raise ValueError(f"wrong mode or capture totals {key}")
        if (any(type(t) is not int or t <= 0 for t in (r.cpu, r.wall, r.native))
                or r.native > r.wall or r.cpu > r.wall):
            raise ValueError(f"unusable clocks {key}")
        outcome = r.defender, r.nextRandom
        if (r.calls != [12, 14, 12, 12] or r.defender not in (1, 3, 4)
                or outcomes.setdefault(r.seed, outcome) != outcome):
            raise ValueError(f"behavior changed {key}")
        index[key] = r
    if len(index) != len(vms) * len(SEEDS) * 2:
        raise ValueError("incomplete fixed turn matrix")
    return index


def compare(rows):
    index = index_rows(rows, VMS)
    pairs = {"active - dormant": [], "active - stock": [], "dormant - stock": [],
             "stock at active position - other stock": [], "stockB - stockA": []}
    for seed in SEEDS:
        if seed < 0:
            continue
        for order in (0, 1):
            pairs["stockB - stockA"].append((index["stockB", seed, order], index["stockA", seed, order]))
        for suffix in "AB":
            first, second = (index["study" + suffix, seed, i] for i in (0, 1))
            active, dormant = (first, second) if first.mode == "active" else (second, first)
            a = index["stock" + suffix, seed, active.order]
            d = index["stock" + suffix, seed, dormant.order]
            pairs["active - dormant"].append((active, dormant))
            pairs["active - stock"].append((active, a))
            pairs["dormant - stock"].append((dormant, d))
            pairs["stock at active position - other stock"].append((a, d))
    report = {}
    for label, group in pairs.items():
        report[label] = {}
        for clock in ("cpu", "wall"):
            values = [(getattr(x, clock) - getattr(y, clock)) / 1e6 for x, y in group]
            report[label][clock] = dict(n=len(values), medianMs=median(values),
                                        medianAbsMs=median(map(abs, values)),
                                        minMs=min(values), maxMs=max(values),
                                        positive=sum(v > 0 for v in values))
    return report


if __name__ == "__main__":
    source = Path(sys.argv[1])
    if source.is_dir():
        rows = [read_turn(source, vm, seed, order)
                for vm in VMS for seed in SEEDS for order in (0, 1)]
        report = compare(rows)
        with Path(sys.argv[2]).open("x") as out:
            for row in rows:
                print(json.dumps(asdict(row), separators=(",", ":")), file=out)
    else:
        report = compare(Row(**json.loads(line)) for line in read_closed(source))
    print(json.dumps(report, indent=2))
