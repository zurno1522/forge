"""ST73y. Bound source gathering and hand deduplication using existing fixed-turn clocks."""
from collections import Counter
import json
from pathlib import Path

import enumeration_matrix
import toggle_matrix

HERE = Path(__file__).resolve().parent
SOURCES = ("enumeration/matrix.jsonl", "enumeration/repeat.jsonl", "enumeration/swap.jsonl", "toggle/matrix.jsonl")


def envelope(record):
    """Only the time outside known nested work could include building the card collection."""
    turn, waits, lists = record["turn"], record["waits"], record["enumeration"]
    controller = waits["controllerNanos"]
    gaps = lists["controllerGapsNanos"]
    if (controller.keys() != {"prepare", "launch", "wait", "cancel", "other"}
            or any(type(n) is not int or n < 0 for n in controller.values())
            or sum(controller.values()) != waits["priorityNanos"] or waits["priorityNanos"] > turn["native"]
            or not gaps.keys() <= {"before", "between", "after", "noEvaluation", "land", "beforeCancel"}):
        raise ValueError("invalid enclosing clocks")
    enumeration_matrix.check_timing(lists, waits, {}, turn["seed"])
    # gapNanos and siteNanos describe the same work. Land has already been
    # removed from the before/between/after/noEvaluation buckets by wait_cost.
    enumeration = sum(lists["siteNanos"].values())
    remaining = controller["other"] - gaps.get("land", 0) - gaps.get("beforeCancel", 0) - enumeration
    return dict(turns=1, nativeNanos=turn["native"], priorityNanos=waits["priorityNanos"],
                enumerationNanos=enumeration, sourceUpperNanos=remaining)


def review(rows, *, switched):
    rows = list(rows)
    (toggle_matrix if switched else enumeration_matrix).compare(rows)
    total = Counter()
    for row in rows:
        if row["turn"]["seed"] >= 0 and row["enumeration"] is not None:
            total.update(envelope(row))
    return dict(total)


if __name__ == "__main__":
    print(json.dumps({p: review(enumeration_matrix.load_matrix(HERE / p), switched=p.startswith("toggle/"))
                      for p in SOURCES}, indent=2))
