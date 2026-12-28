"""ST73s. Reconcile an evaluation side file against independently verified priority windows."""
from collections import Counter
from hashlib import sha256
import json
from pathlib import Path
import sys

from verify_capture import read_closed, verify
from verify_operations import verify_fixture


def windows(edges):
    # The turn reader already checked nesting and per-seat counters.
    pending = land = None
    lands = []
    for line in edges:
        turn, ordinal, nanos, kind, name, seat = line.split()
        if name == "land":
            if not pending or (turn, seat) != (pending[0], pending[2]):
                raise ValueError("land outside owning priority")
            if kind == "enter" and land is None:
                land = int(nanos)
            elif kind == "exit" and land is not None:
                lands.append((land, int(nanos)))
                land = None
            else:
                raise ValueError("invalid land edge")
        if name != "priority":
            continue
        if kind == "enter" and pending is None:
            pending = turn, ordinal, seat, int(nanos)
        elif kind == "exit" and pending and (turn, seat) == (pending[0], pending[2]):
            if land is not None:
                raise ValueError("unclosed land window")
            yield (*pending, int(nanos), lands)
            lands = []
            pending = None
        else:
            raise ValueError("invalid priority edge")
    if pending:
        raise ValueError("unclosed priority window")


def evaluation(line, earliest, latest, threads):
    tag, worker, begin, launch, wait, end, outcome, cancel, joined, interrupted, start, stop, status = line.split()
    worker, begin, launch, wait, end, cancel, joined, start, stop, status = map(
        int, (worker, begin, launch, wait, end, cancel, joined, start, stop, status))
    if tag != "E" or worker <= 0 or worker in threads:
        raise ValueError("unexpected or reused worker")
    threads.add(worker)
    if not earliest <= begin <= launch <= wait <= end <= latest:
        raise ValueError("overlapping evaluation or invalid caller clocks")
    if outcome == "RETURNED":
        if (cancel, joined, interrupted) != (-1, -1, "false") or status not in (1, 2):
            raise ValueError("invalid worker return")
        finish = end
    elif outcome in ("TIMED_OUT", "INTERRUPTED", "ERROR"):
        if not end <= cancel <= joined <= latest or interrupted not in ("true", "false"):
            raise ValueError("missing or invalid cancellation")
        if outcome == "ERROR" and status != 3:
            raise ValueError("missing worker failure")
        finish = joined
    else:
        raise ValueError("unknown get outcome")
    if status == 0:
        if (start, stop) != (-1, -1):
            raise ValueError("unexpected idle worker timestamps")
    elif status not in (1, 2, 3) or not launch <= start <= stop <= (end if outcome == "ERROR" else finish):
        raise ValueError("worker outside its lifetime")
    caller = dict(prepare=launch - begin, launch=wait - launch, wait=end - wait, cancel=joined - cancel)
    # Clip both worker boundaries to the get interval. A cancelled task
    # without an entry marker has no observed start or completion.
    if status == 0:
        parts = dict(before=0, during=0, after=0, neverEntered=end - wait)
    else:
        left = min(end, max(wait, start))
        right = min(end, max(wait, stop))
        parts = dict(before=left - wait, during=right - left, after=end - right, neverEntered=0)
    handling = cancel - end if outcome != "RETURNED" else 0
    return begin, finish, handling, outcome, status, caller, stop - start, parts


def residual(gaps, lands, handling, expected):
    """Carve nested land choices out of the controller gaps that contain them."""
    result = Counter(beforeCancel=handling)
    for name, start, end in gaps:
        result[name] += end - start
    previous = gaps[0][1]
    for left, right in lands:
        if not previous <= left <= right:
            raise ValueError("unordered land windows")
        previous = right
        for name, start, end in gaps:
            if start <= left and right <= end:
                result[name] -= right - left
                result["land"] += right - left
                break
        else:
            raise ValueError("land overlaps evaluation")
    if min(result.values()) < 0 or sum(result.values()) != expected:
        raise ValueError("unbalanced controller gaps")
    return result


def priority_calls(edges, lines, *, include_windows=False):
    digest = sha256(edges).hexdigest()
    header, *events = edges.decode().splitlines()
    threads = {int(header.split()[2])}
    tag, bound, calls, count = lines[0].split()
    calls, count = int(calls), int(count)
    if (tag != "WAITS" or bound != digest or calls < 0 or not 0 <= count <= 8192
            or calls + count != len(lines) - 1):
        raise ValueError("unbound or incomplete wait recording")
    observations = []
    i = 1
    for turn, ordinal, seat, start, stop, lands in windows(events):
        if i >= len(lines):
            raise ValueError("missing priority observation")
        prefix, number, key, owner, n = lines[i].split()
        i += 1
        n = int(n)
        if (prefix, number, key, owner) != ("P", turn, ordinal, seat) or n < 0 or i + n > len(lines):
            raise ValueError("wrong or incomplete priority observation")
        durations, outcomes, workers, get = Counter(), Counter(), Counter(), Counter()
        worker_time = 0
        prior = start
        gaps = []
        handling = 0
        for line in lines[i:i+n]:
            begin, finish, delay, outcome, status, caller, work, parts = evaluation(line, prior, stop, threads)
            gaps.append(("between" if gaps else "before", prior, begin))
            handling += delay
            prior = finish
            durations.update(caller)
            outcomes[outcome] += 1
            workers[("notStarted", "returned", "expired", "threw")[status]] += 1
            worker_time += work
            get.update(parts)
        i += n
        durations["other"] = stop - start - sum(durations.values())
        if durations["other"] < 0 or sum(get.values()) != durations["wait"] or get["during"] > worker_time:
            raise ValueError("priority elapsed mismatch")
        gaps.append(("after" if n else "noEvaluation", prior, stop))
        other = residual(gaps, lands, handling, durations["other"])
        observations.append(dict(otherNanos=other, turn=int(turn), ordinal=int(ordinal), seat=int(seat), evaluations=n,
                                 priorityNanos=stop - start, controllerNanos=durations, workerNanos=worker_time,
                                 getNanos=get, getOutcomes=outcomes, workerOutcomes=workers))
        if include_windows:
            observations[-1].update(gaps=gaps, lands=lands)
    if i != len(lines) or len(observations) != calls or sum(c["evaluations"] for c in observations) != count:
        raise ValueError("extra or missing priority records")
    return observations


def totals(observations):
    durations, outcomes, workers, get = Counter(), Counter(), Counter(), Counter()
    frequencies = Counter()
    elapsed = worker_time = 0
    for call in observations:
        frequencies[call["evaluations"]] += 1
        elapsed += call["priorityNanos"]
        worker_time += call["workerNanos"]
        durations.update(call["controllerNanos"])
        outcomes.update(call["getOutcomes"])
        workers.update(call["workerOutcomes"])
        get.update(call["getNanos"])
    return dict(priorityNanos=elapsed, controllerNanos=dict(durations), workerNanos=worker_time,
                getNanos=dict(get), getOutcomes=dict(outcomes), workerOutcomes=dict(workers),
                evaluationsPerCall=dict(sorted(frequencies.items())))


def partition(edges, lines, expected):
    result = totals(priority_calls(edges, lines))
    if result["priorityNanos"] != expected:
        raise ValueError("priority elapsed mismatch")
    return result


def review(folder):
    if (folder / "fixture").exists():
        turns = verify_fixture(folder)["turns"]
    else:
        report = verify(folder)
        turns = [report["turn"], report["nextOpening"]]
    expected = sum(t["activity"].get("priority", 0) for t in turns)
    return partition((folder / "edges.txt").read_bytes(), read_closed(folder / "waits.txt"), expected)


if __name__ == "__main__":
    print(json.dumps(review(Path(sys.argv[1])), indent=2))
