"""ST73w. Compare the enumeration build with the wait-only build in both JVM orders."""
from collections import Counter
from dataclasses import asdict
import json
from pathlib import Path
from statistics import median
import sys

import enumeration_cost
from turn_cost import Row, SEEDS, index_rows, read_closed, read_turn
import wait_cost
from wait_matrix import check_workers, paired_cost

VMS = ("enumerationA", "waitsA", "waitsB", "enumerationB")


def read(root, vm, seed, order):
    row = read_turn(root, vm, seed, order)
    folder = root / vm / f"{seed}_{order}"
    active = row.mode == "active"
    marked = active and vm.startswith("enumeration")
    if ((folder / "enumeration.txt").exists() != marked or (folder / "waits.txt").exists() != active):
        raise ValueError("unexpected recording mode")
    if marked:
        return dict(turn=asdict(row), **enumeration_cost.review(folder))
    return dict(turn=asdict(row), waits=wait_cost.review(folder) if active else None, enumeration=None)


def check_timing(item, waits, shapes, seed):
    gaps, sites = item["gapNanos"], item["siteNanos"]
    counts, available = item["counts"], item["controllerGapsNanos"]
    if (any(type(n) is not int or n < 0 for group in (gaps, sites, counts, available) for n in group.values())
            or sum(available.values()) != waits["controllerNanos"]["other"]
            or sum(gaps.values()) != sum(sites.values())
            or any(n > available.get(k, 0) for k, n in gaps.items())
            or not gaps.keys() <= {"before", "between", "after", "noEvaluation"}
            or not available.get("before") or not sites or not sites.keys() <= {"OWN", "MAIN"}):
        raise ValueError("invalid enumeration clock partition")
    if (counts["priority"] != sum(waits["evaluationsPerCall"].values())
            or counts["enumerations"] != counts.get("MAIN", 0) + counts.get("OWN", 0)
            or counts["empty"] > counts["enumerations"]
            or counts["ownStackPass"] > counts.get("OWN", 0)
            or counts["skippedSelection"] > counts["priority"]
            or counts["noEnumeration"] > counts["selections"]):
        raise ValueError("invalid enumeration counts")
    shape = item["shapeSha256"], counts
    if shapes.setdefault(seed, shape) != shape:
        raise ValueError("enumeration path changed between orders")


def compare(data):
    data = list(data)
    rows = index_rows((Row(**r["turn"]) for r in data), VMS)
    workers, shapes = {}, {}
    totals = {k: Counter() for k in ("counts", "siteNanos", "gapNanos", "controllerGapsNanos")}
    shares = []
    for record in data:
        row, waits, item = record["turn"], record["waits"], record["enumeration"]
        if row["mode"] != "active":
            if waits is not None or item is not None:
                raise ValueError("unexpected dormant timing")
            continue
        check_workers(row, waits, workers)
        if row["vm"].startswith("enumeration") != (item is not None):
            raise ValueError("missing or unexpected enumeration")
        if item is None:
            continue
        check_timing(item, waits, shapes, row["seed"])
        if row["seed"] >= 0:
            for key, total in totals.items():
                total.update(item[key])
            shares.append(item["gapNanos"].get("before", 0) / item["controllerGapsNanos"]["before"])
    return dict(paired_cost(rows, "enumeration", "waits"), **totals,
                beforeShare=dict(n=len(shares), minimum=min(shares), median=median(shares), maximum=max(shares)))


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
