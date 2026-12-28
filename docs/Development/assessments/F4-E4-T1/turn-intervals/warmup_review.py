"""Compare early and late windows on the two completed fixed schedules. No cutoff selection."""
import json
from pathlib import Path
from statistics import median

import controller_matrix
from enumeration_matrix import load_matrix
import toggle_matrix

HERE = Path(__file__).parent / "toggle"


def windows(data, *, cpu_probe):
    records = list(data)
    # ST73z adds CPU boundaries. Check the additional evidence before
    # comparing it with the earlier experiment.
    if cpu_probe:
        controller_matrix.compare(records)
    paired = toggle_matrix.compare(records)
    measured = [r for r in records if r["turn"]["seed"] >= 0]
    spans = [sum(r["enumeration"]["siteNanos"].values()) for r in measured if r["enumeration"]]
    output = {"medianEnumerationMs": median(spans) / 1e6, "byJvm": {}}
    for vm in toggle_matrix.VMS:
        turns = [row["turn"] for row in records if row["turn"]["vm"] == vm]
        first = next(t for t in turns if (t["seed"], t["order"]) == (-3, 0))
        early = [t for t in turns if 0 <= t["seed"] < 6]
        late = [t for t in turns if 6 <= t["seed"] < 12]
        group = {}
        for clock in ("wall", "cpu"):
            a, b = (median(t[clock] for t in half) for half in (early, late))
            group[clock] = dict(firstMs=first[clock] / 1e6, earlyMs=a / 1e6, lateMs=b / 1e6,
                                lateMinusEarlyMs=(b - a) / 1e6)
        output["byJvm"][vm] = group
    output["baselineOrderWall"] = {k: paired["wall"][k]["baselineOrder"] for k in ("early", "late", "all")}
    return output


if __name__ == "__main__":
    print(json.dumps({name: windows(load_matrix(HERE / name), cpu_probe=name == "cpu.jsonl")
                      for name in ("matrix.jsonl", "cpu.jsonl")}, indent=2))
