"""ST74.2. Validate a repeated fixed workload against the original ST73x positions."""
from collections import Counter
from hashlib import sha256
import json
from pathlib import Path
from statistics import median
import sys

from controller_matrix import PRIOR, behavior, position
from enumeration_matrix import check_timing, load_matrix
from toggle_check import build_hash
from toggle_matrix import VMS, enabled, observation, stats, validate
from turn_cost import read_position
from wait_matrix import check_workers

RUNS = {"first": VMS, "repeat": ("waitsB", "toggleB", "toggleA", "waitsA")}
BLOCKS = range(4)
SEEDS = range(12)
ORDERS = range(2)


def signature(record):
    return sha256(json.dumps(behavior(record), sort_keys=True).encode()).hexdigest()


def reference():
    prior = load_matrix(PRIOR)
    validate(prior)
    return {position(r): signature(r) for r in prior}


def number(block, seed, order):
    return (block * len(SEEDS) + seed) * 2 + order + 1


def collect(root, run, vm, expected):
    name = f"{vm}-{run}"
    build = build_hash(root, name)
    rows = []
    shapes, workers = {}, {}
    for block in BLOCKS:
        for seed in SEEDS:
            for order in ORDERS:
                game = number(block, seed, order)
                folder = root / name / f"{block}_{seed}_{order}"
                turn = read_position(folder, vm, seed, order, game)
                r = observation(turn, folder, build)
                if (turn.mode != "active" or turn.capture != [232, 8, 2]
                        or r["waits"]["priorityNanos"] > turn.native
                        or signature(r) != expected[vm, seed, order]):
                    raise ValueError(f"changed position in {folder}")
                check_workers(r["turn"], r["waits"], workers)
                if r["enumeration"] is not None:
                    check_timing(r["enumeration"], r["waits"], shapes, seed)
                rows.append(dict(block=block, game=game, seed=seed, order=order, cpu=turn.cpu,
                                 wall=turn.wall, native=turn.native, behavior=signature(r)))
    check_vm(vm, rows, expected)
    return dict(vm=vm, run=run, build=build, rows=rows)


def check_vm(vm, rows, expected):
    index = {}
    for r in rows:
        b, s, i = r["block"], r["seed"], r["order"]
        if (any(type(v) is not int for v in (b, s, i, r["game"]))
                or b not in BLOCKS or s not in SEEDS or i not in ORDERS or (b, s, i) in index
                or r["game"] != number(b, s, i) or r["behavior"] != expected[vm, s, i]):
            raise ValueError("duplicate, foreign or shifted position")
        if (any(type(r[k]) is not int or r[k] <= 0 for k in ("wall", "cpu", "native"))
                or max(r["native"], r["cpu"]) > r["wall"]):
            raise ValueError("invalid timing")
        index[b, s, i] = r
    if len(index) != len(BLOCKS) * len(SEEDS) * 2:
        raise ValueError("missing fixed position")
    return index


def checked(matrices, environment):
    expected = reference()
    builds, result = {}, {}
    schedule = [(run, vm) for run, vms in RUNS.items() for vm in vms]
    if environment["schedule"] != [list(entry) for entry in schedule]:
        raise ValueError("unexpected recorded launch order")
    for (run, vm), sample in zip(schedule, matrices, strict=True):
        if (sample["run"], sample["vm"]) != (run, vm):
            raise ValueError("unexpected launch order")
        if builds.setdefault(vm[:-1], sample["build"]) != sample["build"]:
            raise ValueError("changed build")
        result[run, vm] = check_vm(vm, sample["rows"], expected)
    if builds["toggle"] == builds["waits"]:
        raise ValueError("missing independent baseline")
    if builds != environment["builds"]:
        raise ValueError("builds differ from launch record")
    return result


def paired(index, run, suffix, block, clock):
    differences = []
    for seed in SEEDS:
        on = int(not enabled("toggle" + suffix, seed, 0))
        toggle, baseline = (index[run, arm + suffix] for arm in ("toggle", "waits"))
        active, inactive = (toggle[block, seed, i][clock] for i in (on, 1 - on))
        control, other = (baseline[block, seed, i][clock] for i in (on, 1 - on))
        differences.append(dict(within=active - inactive, baselineOrder=control - other,
                                adjusted=(active - inactive) - (control - other)))
    return {k: stats([d[k] for d in differences]) for k in differences[0]}


def compare(matrices, environment):
    index = checked(matrices, environment)
    result = {}
    issues = []
    for run, vms in RUNS.items():
        clocks = {}
        for clock in ("wall", "cpu"):
            windows, pairs = {}, {}
            for vm in vms:
                rows = index[run, vm]
                drift = stats([rows[3, seed, i][clock] - rows[2, seed, i][clock]
                               for seed in SEEDS for i in ORDERS])
                windows[vm] = dict(firstMs=rows[0, 0, 0][clock] / 1e6,
                                   blockMediansMs=[median(rows[b, s, i][clock] for s in SEEDS for i in ORDERS)
                                                   / 1e6 for b in BLOCKS], drift=drift)
                if clock == "wall" and abs(drift["medianMs"]) >= 3:
                    issues.append([run, vm, "drift"])
            for suffix in "AB":
                for block in (2, 3):
                    key = f"{suffix}{block}"
                    p = paired(index, run, suffix, block, clock)
                    pairs[key] = p
                    if clock == "wall":
                        for k in ("baselineOrder", "adjusted"):
                            if abs(p[k]["medianMs"]) >= 3:
                                issues.append([run, key, k])
                        if p["adjusted"]["medianAbsMs"] > 5.73:
                            issues.append([run, key, "variability"])
            clocks[clock] = dict(windows=windows, pairs=pairs)
        result[run] = clocks
    return dict(status="INCONCLUSIVE" if issues else "PASSED", issues=issues,
                counts=dict(Counter(i[-1] for i in issues)), runs=result)


if __name__ == "__main__":
    source = Path(sys.argv[1])
    if source.is_dir():
        expected = reference()
        matrices = [collect(source, run, vm, expected) for run, vms in RUNS.items() for vm in vms]
        report = compare(matrices, json.loads((source / "environment.json").read_text()))
        with Path(sys.argv[2]).open("x") as out:
            for sample in matrices:
                print(json.dumps(sample, separators=(",", ":")), file=out)
    else:
        report = compare(load_matrix(source), json.loads(Path(sys.argv[2]).read_text()))
    print(json.dumps(report, indent=2))
