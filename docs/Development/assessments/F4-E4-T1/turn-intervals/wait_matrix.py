"""Compare incremental timing of the wait hooks against the original turn hooks."""
from dataclasses import asdict
import json
from pathlib import Path
from statistics import median
import sys

from turn_cost import Row, SEEDS, index_rows, read_closed, read_turn
from wait_cost import review

VMS = ("waitsA", "previousA", "previousB", "waitsB")


def read(root, vm, seed, order):
    row = read_turn(root, vm, seed, order)
    folder = root / vm / f"{seed}_{order}"
    active = vm.startswith("waits") and row.mode == "active"
    if (folder / "waits.txt").exists() != active:
        raise ValueError("unexpected or missing wait evidence")
    return dict(turn=asdict(row), waits=review(folder) if active else None)


def check_workers(row, waits, counts):
    if not waits or sum(waits["controllerNanos"].values()) != waits["priorityNanos"]:
        raise ValueError("missing or inconsistent wait recording")
    split = waits["getNanos"]
    if (split.keys() != {"before", "during", "after", "neverEntered"}
            or any(type(n) is not int or n < 0 for n in split.values())
            or sum(split.values()) != waits["controllerNanos"]["wait"]
            or split["during"] > waits["workerNanos"] or split["neverEntered"]):
        raise ValueError("inconsistent get partition")
    frequency = waits["evaluationsPerCall"]
    workers = sum(int(n) * calls for n, calls in frequency.items())
    if (sum(frequency.values()) != sum(row["calls"]) or workers == 0
            or waits["getOutcomes"] != {"RETURNED": workers}
            or waits["workerOutcomes"] != {"returned": workers}
            or counts.setdefault(row["seed"], frequency) != frequency):
        raise ValueError("different worker coverage")


def paired_cost(rows, current, baseline):
    output = {}
    for clock in ("cpu", "wall"):
        groups = {key: [] for key in ("active", "dormant", "incremental")}
        for seed in SEEDS:
            if seed < 0:
                continue
            for suffix in "AB":
                for order in (0, 1):
                    newer = rows[current + suffix, seed, order]
                    prior = rows[baseline + suffix, seed, order]
                    groups[newer.mode].append((getattr(newer, clock) - getattr(prior, clock)) / 1e6)
                groups["incremental"].append(groups["active"][-1] - groups["dormant"][-1])
        output[clock] = {name: dict(n=len(values), medianMs=median(values),
                                    medianAbsMs=median(map(abs, values)),
                                    firstBlockMedianMs=median(values[::2]), secondBlockMedianMs=median(values[1::2]),
                                    positive=sum(v > 0 for v in values))
                         for name, values in groups.items()}
    return output


def compare(data):
    data = list(data)
    rows = index_rows((Row(**record["turn"]) for record in data), VMS)
    counts = {}
    measured = []
    for record in data:
        row, waits = record["turn"], record["waits"]
        if not row["vm"].startswith("waits") or row["mode"] != "active":
            if waits is not None:
                raise ValueError("unexpected wait recording")
            continue
        check_workers(row, waits, counts)
        if row["seed"] >= 0:
            measured.append(waits)
    output = paired_cost(rows, "waits", "previous")
    output["measuredControllerNanos"] = {key: sum(r["controllerNanos"][key] for r in measured)
                                          for key in measured[0]["controllerNanos"]}
    output["measuredGetNanos"] = {key: sum(r["getNanos"][key] for r in measured)
                                  for key in measured[0]["getNanos"]}
    output["evaluations"] = sum(r["getOutcomes"]["RETURNED"] for r in measured)
    return output


if __name__ == "__main__":
    source = Path(sys.argv[1])
    if source.is_dir():
        data = [read(source, vm, seed, order) for vm in VMS for seed in SEEDS for order in (0, 1)]
        result = compare(data)
        with Path(sys.argv[2]).open("x") as out:
            for item in data:
                print(json.dumps(item, separators=(",", ":")), file=out)
    else:
        result = compare(json.loads(line) for line in read_closed(source))
    print(json.dumps(result, indent=2))
