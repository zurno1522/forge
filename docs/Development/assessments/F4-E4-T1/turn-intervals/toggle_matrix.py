"""ST73x. Paired fixed-turn cost when only list recording switches within a JVM."""
from dataclasses import asdict
from hashlib import sha256
import json
from pathlib import Path
from statistics import median
import sys

from enumeration_matrix import check_timing
from toggle_check import build_hash, evidence
from turn_cost import Row, SEEDS, index_rows, read_closed, read_turn
from wait_matrix import check_workers

VMS = ("toggleA", "waitsA", "waitsB", "toggleB")


def enabled(vm, seed, order):
    return vm.startswith("toggle") and (bool((seed + order) % 2) != vm.endswith("B"))


def read(root):
    for vm in VMS:
        build = build_hash(root, vm)
        for seed in SEEDS:
            for order in (0, 1):
                row = read_turn(root, vm, seed, order)
                folder = root / vm / f"{seed}_{order}"
                clocks = evidence(folder, enabled(vm, seed, order))
                owners = [line for line in read_closed(folder / "waits.txt") if line.startswith("P ")]
                yield dict(turn=asdict(row), build=build,
                           workerShape=sha256("\n".join(owners).encode()).hexdigest(), **clocks)


def validate(records):
    index = index_rows((Row(**r["turn"]) for r in records), VMS, always_active=True)
    builds, workers, owners, shapes = {}, {}, {}, {}
    for record in records:
        row, waits, item = record["turn"], record["waits"], record["enumeration"]
        vm, seed = row["vm"], row["seed"]
        if builds.setdefault(vm[:-1], record["build"]) != record["build"]:
            raise ValueError("different compiled build for reversed order")
        check_workers(row, waits, workers)
        if owners.setdefault(seed, record["workerShape"]) != record["workerShape"]:
            raise ValueError("different evaluation owners")
        if enabled(vm, seed, row["order"]) != (item is not None):
            raise ValueError("unexpected enumeration activation")
        if item is not None:
            check_timing(item, waits, shapes, seed)
    if builds["toggle"] == builds["waits"]:
        raise ValueError("missing independent wait build")
    return index


def differences(index, seed, suffix, clock):
    # Align the baseline by the actual position of the enabled turn.
    on = int(not enabled("toggle" + suffix, seed, 0))
    def times(build):
        return [getattr(index[build + suffix, seed, i], clock) for i in (on, 1 - on)]
    active, inactive = times("toggle")
    first, second = times("waits")
    return dict(within=active - inactive, baselineOrder=first - second,
                adjusted=(active - inactive) - (first - second), disabledVsBaseline=inactive - second)


def stats(values):
    return dict(n=len(values), medianMs=median(values) / 1e6,
                medianAbsMs=median(map(abs, values)) / 1e6, positive=sum(v > 0 for v in values))


def compare(data):
    index = validate(list(data))
    result = {}
    for clock in ("cpu", "wall"):
        rows = [(seed, suffix, differences(index, seed, suffix, clock))
                for seed in SEEDS if seed >= 0 for suffix in "AB"]
        groups = {"all": rows, "early": rows[:12], "late": rows[12:],
                  "blockA": rows[::2], "blockB": rows[1::2],
                  "enabledFirst": [r for r in rows if enabled("toggle" + r[1], r[0], 0)],
                  "enabledSecond": [r for r in rows if enabled("toggle" + r[1], r[0], 1)]}
        result[clock] = {group: {key: stats([values[key] for _, _, values in subset])
                                 for key in rows[0][2]} for group, subset in groups.items()}
    return result


if __name__ == "__main__":
    source = Path(sys.argv[1])
    if source.is_dir():
        data = list(read(source))
        report = compare(data)
        with Path(sys.argv[2]).open("x") as out:
            for item in data:
                print(json.dumps(item, separators=(",", ":")), file=out)
    else:
        report = compare(json.loads(line) for line in read_closed(source))
    print(json.dumps(report, indent=2))
