"""Verify ability enumeration against original priority, evaluation and land clocks."""
from collections import Counter
from hashlib import sha256
import json
from pathlib import Path
import sys

from verify_capture import read_closed, verify
from verify_operations import verify_fixture
from wait_cost import priority_calls, totals


def bind(edges, waits, lines):
    if not waits.endswith(b"\n") or not lines:
        raise ValueError("incomplete enumeration inputs")
    calls = priority_calls(edges, waits.decode().splitlines(), include_windows=True)
    tag, parent, size, count = lines[0].split()
    if (tag != "ENUM" or parent != sha256(waits).hexdigest() or int(size) != len(calls)
            or not 0 <= int(count) <= 8192):
        raise ValueError("foreign or invalid enumeration header")
    rows = iter(lines[1:])

    def take():
        line = next(rows, None)
        if line is None:
            raise ValueError("missing enumeration row")
        return line.split()

    selections = 0
    for call in calls:
        tag, turn, ordinal, seat, n = take()
        if (tag != "P" or (int(turn), int(ordinal), int(seat)) !=
                (call["turn"], call["ordinal"], call["seat"]) or not 0 <= int(n) <= int(count) - selections):
            raise ValueError("wrong priority call or selection count")
        selections += int(n)
        call["selections"] = []
        prior = call["gaps"][0][1]
        for _ in range(int(n)):
            tag, length, passed = take()
            if tag != "S" or length not in ("0", "1", "2") or passed not in ("true", "false"):
                raise ValueError("invalid selection")
            spans = []
            for _ in range(int(length)):
                site, start, end, cards, abilities = take()
                start, end, cards, abilities = map(int, (start, end, cards, abilities))
                if not prior <= start <= end or min(cards, abilities) < 0 or (not cards and abilities):
                    raise ValueError("invalid enumeration clocks or list sizes")
                prior = end
                gap = next((name for name, left, right in call["gaps"] if left <= start <= end <= right), None)
                if gap is None or any(left < end and start < right for left, right in call["lands"]):
                    raise ValueError("enumeration outside controller gaps")
                spans.append((site, gap, cards, abilities, end - start))
            sites = [span[0] for span in spans]
            if sites not in ([], ["OWN"], ["MAIN"], ["OWN", "MAIN"]) or (passed == "true" and sites != ["OWN"]):
                raise ValueError("invalid enumeration path")
            call["selections"].append((passed == "true", spans))
    if selections != int(count) or next(rows, None) is not None:
        raise ValueError("incomplete or extra enumeration data")
    return calls


def summarize(calls):
    counts, sites, gaps, available = Counter(), Counter(), Counter(), Counter()
    shapes = []
    for call in calls:
        selections = call["selections"]
        counts["priority"] += 1
        counts["skippedSelection"] += not selections
        counts["selections"] += len(selections)
        available.update(call["otherNanos"])
        shape = []
        for passed, spans in selections:
            counts["ownStackPass"] += passed
            counts["noEnumeration"] += not spans
            shape.append((passed, [span[:4] for span in spans]))
            for site, gap, cards, abilities, nanos in spans:
                counts["enumerations"] += 1
                counts[site] += 1
                counts["empty"] += abilities == 0
                counts["cards"] += cards
                counts["abilities"] += abilities
                sites[site] += nanos
                gaps[gap] += nanos
        shapes.append((call["turn"], call["ordinal"], call["seat"], shape))
    if any(elapsed > available[name] for name, elapsed in gaps.items()):
        raise ValueError("enumeration exceeds residual time")
    return dict(counts=dict(counts), siteNanos=dict(sites), gapNanos=dict(gaps),
                controllerGapsNanos=dict(available), shapeSha256=sha256(json.dumps(shapes).encode()).hexdigest())


def review(folder):
    if (folder / "fixture").exists():
        turns = verify_fixture(folder)["turns"]
    else:
        checked = verify(folder)
        turns = [checked["turn"], checked["nextOpening"]]
    calls = bind((folder / "edges.txt").read_bytes(), (folder / "waits.txt").read_bytes(),
                 read_closed(folder / "enumeration.txt"))
    waits = totals(calls)
    if waits["priorityNanos"] != sum(t["activity"].get("priority", 0) for t in turns):
        raise ValueError("different priority duration")
    return dict(waits=waits, enumeration=summarize(calls))


if __name__ == "__main__":
    print(json.dumps(review(Path(sys.argv[1])), indent=2))
