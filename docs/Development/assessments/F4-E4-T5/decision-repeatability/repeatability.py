"""Validate the fixed guarded spell study, including incomplete comparisons."""
import gzip
import json
from pathlib import Path
import sys

sys.path.insert(0, str(Path(__file__).resolve().parents[5] / "tools/commander-benchmark"))
from picker_cost import measure
from schedule import unique_fields

OPTIONS = ["Rumbling Baloth", "Collected Company"]
PAIRED = ("PAIRED", "PRUNED_PAIR")


# Ordered by prior charge, then whole-second allowance. Only funded cells enter.
TURN_CELLS = [(prior, limit) for prior in (1500, 2500, 3500)
              for limit in (2000, 3000, 4000, 5000) if prior < limit]


def schedule(run):
    if run not in range(9):
        raise ValueError("unexpected run")
    size = (8, 8, 8, 2, 2, len(TURN_CELLS), len(TURN_CELLS), 4, 4)[run]
    order = range(size - 1, -1, -1) if run in (2, 4, 6, 8) else range(size)
    for stream in range(-1 if run >= 7 else 0, 1 if run == 0 else 8):
        for hits in ((10, 6) if run == 8 else (6, 10)):
            for i in order:
                yield run, stream, hits, (max(0, stream) + i) % size


def checked(rows, runs):
    index, seeds, owners = {}, {}, {}
    order = (key for run in runs for key in schedule(run))
    for key, row in zip(order, rows, strict=True):
        run, stream, hits, condition = key
        observed = tuple(row[k] for k in ("run", "stream", "hits", "condition"))
        seed = row["seed"]
        if (key != observed or any(type(n) is not int for n in (*observed, seed, row["returned"]))
                or row["options"] != OPTIONS or row["returned"] not in (0, 1)):
            raise ValueError("position, candidate or order mismatch")
        owner = run, stream, hits
        # java.util.Random takes only the low 48 seed bits.
        if (seeds.setdefault(owner, seed) != seed
                or owners.setdefault(seed % (1 << 48), owner) != owner):
            raise ValueError("stream drift or reuse")
        fixed = run in (3, 4)
        call = measure(row["call"], staged=True, evidence=True, work=True,
                       clock="workload" if fixed else "operations")
        evidence, clock = call["evidence"], call["turnClock"]
        request = (450 if fixed or condition % 2 == 0 else 750) * 1_000_000
        balance = (1 if condition & 2 else 2) * 1_000_000_000
        allowance = 2_000_000_000
        if run >= 7:
            allowance = 4_000_000_000
            balance = allowance if condition < 2 else 2_500_000_000
            request = (750 if condition % 2 == 0 else 1500) * 1_000_000
        elif run >= 5:
            prior, limit = TURN_CELLS[condition]
            allowance = limit * 1_000_000
            balance = allowance - prior * 1_000_000
            request = min(750_000_000, balance)
        if run >= 5 and call["limitNanos"] != min(2 * request, balance):
            raise ValueError("unexpected extended grant")
        if (clock["turnBudgetNanos"] != allowance or clock["remainingNanos"] != balance
                or call["mode"] != "MAIN" or call["requestedNanos"] != request
                or call["budgetNanos"] != (None if fixed else request) or evidence["candidates"] != 2
                or evidence["playCap"] != 6 or evidence["truncated"]
                or ((fixed or (run < 3 and condition >= 4)) and evidence["pruned"])
                or row["returned"] != (evidence["selected"] or 0)):
            raise ValueError("changed treatment or selection")
        horizon = 1 if fixed and condition == 0 else 6
        if fixed and call["comparison"] in PAIRED and call["pairedRounds"] != horizon:
            raise ValueError("incomplete fixed depth")
        for attempt in evidence["attempts"]:
            work = attempt["work"]
            if (attempt["round"] >= horizon or work.get("checksTruncated")
                    or work["startOffsetNanos"] + attempt["nanos"] > clock["chargedNanos"]
                    or (attempt["scored"] and not work["submissions"])):
                raise ValueError("unverified horizon, elapsed charge or spell follow-up")
        index[key] = call
    return index


def choice(call):
    return call["evidence"]["selected"] if call["comparison"] in PAIRED else None


def group(calls, controls):
    # Adjacent independent streams form a pair even if one failed. Never re-pair survivors.
    choices = list(map(choice, calls))
    eligible = [(x, y) for x, y in zip(choices[::2], choices[1::2], strict=True)
                if x is not None and y is not None]
    matched = [(c, other) for c, other in zip(calls, controls, strict=True)
               if choice(c) is not None and choice(other) is not None]
    dropped = [(x, y) for x, y in matched if x["comparison"] == "PRUNED_PAIR"]

    def depth(call):
        return tuple(sum(a["scored"] and a["candidate"] == i for a in call["evidence"]["attempts"])
                     for i in (0, 1))

    same = [(x, y) for x, y in dropped if depth(x) == depth(y)]
    return dict(searches=len(calls), compared=sum(v is not None for v in choices),
                overrides=choices.count(1),
                oneRoundOverrides=sum(choice(c) == 1 and c["pairedRounds"] == 1 for c in calls),
                both=len(eligible), agree=sum(x == y for x, y in eligible),
                bothOverride=sum(x == y == 1 for x, y in eligible),
                matchedControls=len(matched),
                controlDisagreements=sum(choice(x) != choice(y) for x, y in matched),
                prunedWithControl=len(dropped),
                prunedDisagreements=sum(choice(x) != choice(y) for x, y in dropped),
                sameDepth=len(same), sameDepthDisagreements=sum(choice(x) != choice(y) for x, y in same))


def report(index):
    result = {}
    for hits in (6, 10):
        for k in range(4):
            def calls(condition):
                return [index[run, stream, hits, condition] for run in (1, 2) for stream in range(8)]
            key = f"{hits} hits / {1000 if k & 2 else 2000} left / {750 if k % 2 else 450} ms"
            result[key] = group(calls(k), calls(k + 4))
    return result


def read(path):
    opener = gzip.open if path.suffix == ".gz" else open
    with opener(path, "rt") as source:
        for line in source:
            if not line.endswith("\n"):
                raise ValueError("incomplete observation")
            yield json.loads(line, object_pairs_hook=unique_fields)


if __name__ == "__main__":
    if len(sys.argv) == 3:
        index = checked(read(Path(sys.argv[2])), [int(sys.argv[1])])
        print(len(index), "fixed searches verified")
    else:
        index = checked(read(Path(__file__).with_name("observations.jsonl.gz")), [1, 2])
        print(json.dumps(report(index), indent=2))
