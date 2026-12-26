"""Reconcile offline fixed-work markers before any live profiling."""
import argparse
from collections import defaultdict
from itertools import product
from pathlib import Path
from statistics import median
from typing import NamedTuple

MODES = ("MAIN", "RESPOND")
RECORDED = (1, 2, 5, 6)


class Marker(NamedTuple):
    begin: int
    end: int
    direction: str
    offset: int
    thread: int


def matched_intervals(expected, markers, samples, loss):
    """Expected checks are in invocation order. JFR file order can differ across buffers."""
    if loss:
        raise ValueError("JFR data loss")
    ordered = sorted(markers)
    keys = [(m.thread, m.direction, m.offset) for m in ordered]
    if len(set(keys)) != len(keys):
        raise ValueError("ambiguous advance marker")
    if len(expected) % 2 or keys != expected:
        raise ValueError("missing, unexpected or reordered boundary")
    if any(m.begin > m.end or m.offset < 0 for m in ordered) or any(
            b.begin < a.end for a, b in zip(ordered, ordered[1:])):
        raise ValueError("overlapping or reversed clock brackets")
    matched = []
    for a, b in zip(ordered[::2], ordered[1::2]):
        if a.direction != "open" or b.direction != "close" or a.thread != b.thread or b.offset < a.offset:
            raise ValueError("incomplete advance")
        duration = b.offset - a.offset
        if not b.begin - a.end <= duration <= b.end - a.begin:
            raise ValueError("advance duration outside JFR brackets")
        inside = []
        for time, thread, truncated in samples:
            if thread == a.thread and a.end < time < b.begin:
                if truncated:
                    raise ValueError("truncated stack in advance")
                inside.append((time, thread))
        matched.append((duration, inside))
    return matched


def intervals(expected, markers, samples, loss):
    matches = matched_intervals(expected, markers, samples, loss)
    return [duration for duration, _ in matches], sum(len(samples) for _, samples in matches)


def read_events(path):
    markers, samples, loss = defaultdict(list), defaultdict(list), set()
    for line in path.read_text().splitlines():
        kind, batch, *fields = line.split()
        block = int(batch)
        if block not in RECORDED:
            raise ValueError("unexpected recording")
        if kind == "MARK":
            start, end, direction, offset, thread = fields
            markers[block].append(Marker(int(start), int(end), direction, int(offset), int(thread)))
        elif kind == "LOSS":
            loss.add(block)
        elif kind == "STACK":
            samples[block].append(tuple(map(int, fields)))
        else:
            raise ValueError("unknown recording event")
    return markers, samples, loss


def read_calls(path, mirror=False, signatures=None):
    expected = defaultdict(list)
    charges = {}
    if signatures is None:
        signatures = {}
    rows = path.read_text().splitlines()
    blocks = [step ^ int(mirror) for step in range(8)]
    order = [(b, s, m, (b + s + i) % 2, c) for b, s, m, i, c in product(
        blocks, range(3), MODES, range(2), range(2))]
    if len(rows) != len(order):
        raise ValueError("incomplete fixed-work matrix")
    for line, key in zip(rows, order):
        kind, block, seed, mode, enabled, candidate, score, pick, thread, sites, *counts = line.split()
        block, seed, enabled, candidate = map(int, (block, seed, enabled, candidate))
        if kind != "SAMPLE" or (block, seed, mode, enabled, candidate) != key:
            raise ValueError("unmatched condition or candidate")
        loops, choices, passes, submissions, before, after, elapsed, first = map(int, counts)
        sequence = sites.split(",")
        signature = int(score), int(pick), sites, loops, choices, passes, submissions
        if signatures.setdefault((mode, seed, candidate), signature) != signature:
            raise ValueError("score, choice or work changed")
        if (sequence.count("BEFORE_ADVANCE") != 1 or sequence.count("AFTER_ADVANCE") != 1
                or sequence.index("BEFORE_ADVANCE") + 1 != sequence.index("AFTER_ADVANCE")
                or sequence.count("AFTER_CHOICE") != choices or passes + submissions != choices
                or not 0 < first < elapsed or not 0 <= before < after <= (first if not candidate else elapsed - first)):
            raise ValueError("inconsistent fixture work")
        charge = elapsed, first, pick, thread
        if candidate == 0:
            charges[key[:-1]] = charge, after - before
        else:
            previous, duration = charges[key[:-1]]
            if charge != previous:
                raise ValueError("mismatched search totals")
            charges[key[:-1]] = charge, duration + after - before
        if block in RECORDED and enabled:
            expected[block].extend([(int(thread), "open", before), (int(thread), "close", after)])
    return charges, expected


def compare(charges, mode, recording, enabled, combined=False):
    """Use adjacent blocks to compare with JFR off and the same block for markers alone."""
    differences, ratios = [], []
    changed = 0
    for (b, seed, m, e), ((total, *_), _) in charges.items():
        if m != mode or (b in RECORDED) != recording or e != enabled:
            continue
        control = (b ^ 1, seed, m, 0) if recording and (combined or not enabled) else (b, seed, m, 0)
        original = charges[control][0][0]
        differences.append((total - original) / 1e6)
        ratios.append(100 * (total / original - 1))
        changed += any((total > limit) != (original > limit) for limit in (450_000_000, 900_000_000))
    return differences, ratios, changed


def summary(charges):
    for mode in MODES:
        print(mode, "median ms and range across individual searches")
        for record, enabled in product((False, True), range(2)):
            subset = [entry for (b, _, m, e), entry in charges.items()
                      if m == mode and (b in RECORDED) == record and e == enabled]
            elapsed = [c[0] / 1e6 for c, _ in subset]
            advances = [d / 1e6 for _, d in subset]
            print("jfr", int(record), "markers", enabled, "n", len(subset),
                  "picker", median(elapsed), min(elapsed), max(elapsed),
                  "advance", median(advances), min(advances), max(advances))
            if enabled or record:
                differences, ratios, changed = compare(charges, mode, record, enabled)
                print("paired", "marker" if enabled else "JFR", "change ms",
                      median(differences), min(differences), max(differences),
                      "percent", median(ratios), min(ratios), max(ratios), "cutoff changes", changed)
        differences, ratios, changed = compare(charges, mode, True, 1, combined=True)
        print("paired JFR plus markers change ms", median(differences), min(differences), max(differences),
              "percent", median(ratios), min(ratios), max(ratios), "cutoff changes", changed)
        print("above nominal soft / hard, first above soft",
              [sum(c[0][i] > limit for k, c in charges.items() if k[2] == mode)
               for i, limit in [(0, 450_000_000), (0, 900_000_000), (1, 450_000_000)]])


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("directory", type=Path, nargs="?", default=Path(__file__).parent)
    parser.add_argument("--mirror", action="store_true", help="use reversed blocks and check original work")
    args = parser.parse_args()
    base = args.directory
    signatures = {}
    if args.mirror:
        read_calls(Path(__file__).with_name("samples.txt"), signatures=signatures)
    charges, expected = read_calls(base / "samples.txt", args.mirror, signatures)
    markers, stacks, loss = read_events(base / "events.txt")
    for block in RECORDED:
        pairs, count = intervals(expected[block], markers[block], stacks[block], block in loss)
        print(block, "pairs", len(pairs), "inside", count,
              "max bracket ns", max(m.end - m.begin for m in markers[block]))
    summary(charges)
