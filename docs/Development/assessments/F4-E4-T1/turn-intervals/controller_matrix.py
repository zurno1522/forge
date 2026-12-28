"""Compare original thread CPU partitions for matched positions in the two ST73z builds."""
import json
from pathlib import Path
from statistics import median
import sys

from accounting import ACTIONS
from controller_cpu import read_cpu
from enumeration_matrix import load_matrix
import toggle_matrix
from turn_cost import SEEDS
from verify_capture import verify

PRIOR = Path(__file__).parent / "toggle/matrix.jsonl"
PARTS = (ACTIONS - {"land"}) | {"residual", "outsideTurns"}


def read(root):
    for row in toggle_matrix.read(root):
        turn = row["turn"]
        folder = root / turn["vm"] / f'{turn["seed"]}_{turn["order"]}'
        evidence = verify(folder)
        cpu = read_cpu(folder, [evidence["turn"], evidence["nextOpening"]])
        yield dict(row, controller=cpu)


def position(row):
    turn = row["turn"]
    return turn["vm"], turn["seed"], turn["order"]


def behavior(row):
    turn = row["turn"]
    item = row["enumeration"]
    return (turn["defender"], turn["nextRandom"], turn["calls"], row["workerShape"],
            item and (item["shapeSha256"], item["counts"]))


def checked(data, prior):
    toggle_matrix.validate(data)
    toggle_matrix.validate(prior)
    reference = {position(r): behavior(r) for r in prior}
    index = {}
    previous = {}
    for row in sorted(data, key=position):
        key = position(row)
        if behavior(row) != reference[key]:
            raise ValueError("different behavior from ST73x")
        vm, _, _ = key
        cpu = row["controller"]
        parts = cpu["activityNanos"]
        start, end = cpu["compilerStartMs"], cpu["compilerEndMs"]
        land = cpu["landWithinPriorityNanos"]
        if (parts.keys() != PARTS or any(type(n) is not int or n < 0 for n in parts.values())
                or sum(parts.values()) != row["turn"]["cpu"]
                or type(land) is not int or not 0 <= land <= parts["priority"]):
            raise ValueError("invalid controller partition")
        if type(start) is not int or type(end) is not int or not previous.get(vm, 0) <= start <= end:
            raise ValueError("compiler clock moved backwards")
        previous[vm] = end
        index[key] = dict(parts, total=row["turn"]["cpu"], outsidePriority=row["turn"]["cpu"] - parts["priority"],
                          landWithinPriority=land, compilerMs=end - start)
    return index


def disabled(index, seeds, suffixes):
    diffs = []
    for seed in seeds:
        for suffix in suffixes:
            off = int(toggle_matrix.enabled("toggle" + suffix, seed, 0))
            changed, baseline = (index[vm + suffix, seed, off] for vm in ("toggle", "waits"))
            diffs.append({k: changed[k] - baseline[k] for k in changed if k != "compilerMs"})
    result = {}
    for k in sorted(diffs[0]):
        values = [row[k] for row in diffs]
        result[k] = dict(toggle_matrix.stats(values), totalNanos=sum(values))
    return result


def compare(data):
    data = list(data)
    index = checked(data, load_matrix(PRIOR))
    seeds = [s for s in SEEDS if s >= 0]
    halves = {"early": seeds[:6], "late": seeds[6:]}
    groups = {name: disabled(index, group, "AB") for name, group in halves.items()}
    groups.update(all=disabled(index, seeds, "AB"), blockA=disabled(index, seeds, "A"),
                  blockB=disabled(index, seeds, "B"))
    compiler = {}
    for vm in toggle_matrix.VMS:
        compiler[vm] = {name: median(index[vm, s, order]["compilerMs"] for s in group for order in (0, 1))
                        for name, group in dict(halves, warmup=[s for s in SEEDS if s < 0]).items()}
    original = toggle_matrix.compare(data)
    return dict(disabledVsBaseline=groups, medianJvmCompilationMs=compiler,
                pairedCpu=original["cpu"]["all"], pairedWall=original["wall"]["all"])


if __name__ == "__main__":
    source = Path(sys.argv[1])
    if source.is_dir():
        data = list(read(source))
        report = compare(data)
        with Path(sys.argv[2]).open("x") as out:
            for row in data:
                print(json.dumps(row, separators=(",", ":")), file=out)
    else:
        report = compare(load_matrix(source))
    print(json.dumps(report, indent=2))
