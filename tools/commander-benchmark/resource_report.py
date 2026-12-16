"""Summarize observed process costs of a Commander development plan."""
import argparse
from collections import Counter
import json
import math
from pathlib import Path
from statistics import median

from report import parent_attempts
from schedule import build_schedule, digest, load_json


def distribution(values):
    ordered = sorted(v for v in values if v is not None)
    if not ordered:
        return {"observed": 0, "median": None, "p95": None, "maximum": None}
    return {"observed": len(ordered), "median": median(ordered),
            "p95": ordered[math.ceil(.95 * len(ordered)) - 1], "maximum": ordered[-1]}


def seconds(value):
    if type(value) not in (int, float) or not math.isfinite(value) or value < 0:
        raise ValueError("expected finite nonnegative seconds")
    return value


def measurement(process, status):
    game, wall = process["gameTimeout"], process["wallTimeout"]
    if (process["version"] != "COMMANDER_PROCESS_V1" or type(game) is not bool or type(wall) is not bool
            or (game and wall) or type(process["exitCode"]) is not int or status == "UNSTARTED"):
        raise ValueError("invalid process evidence")
    # Exit 86 takes precedence over a coincident deadline in the supervisor.
    if (process["exitCode"] == 86) != (status == "EVALUATION_ABANDONED"):
        raise ValueError("inconsistent worker abandonment")
    if status != "EVALUATION_ABANDONED" and (game or wall) != (status == "TIMEOUT"):
        raise ValueError("inconsistent timeout evidence")
    if status == "CHILD_FAILURE" and process["exitCode"] == 0:
        raise ValueError("child failure with successful exit")
    elapsed = seconds(process["launchToReapSeconds"])
    startup = process["launchToGameSeconds"]
    if startup is not None and seconds(startup) > elapsed:
        raise ValueError("release follows reap")
    if (game and startup is None) or (status == "NORMAL" and (startup is None or process["exitCode"] != 0)):
        raise ValueError("missing release or successful exit")
    prep = process.get("slotPreparationSeconds")
    cleanup = process.get("supervisorCleanupSeconds")
    match = process.get("nativeMatchNanos")
    if prep is not None:
        seconds(prep)
    # Allow for floating-point subtraction of the parent's monotonic readings.
    released = elapsed - (startup or 0)
    if cleanup is not None and seconds(cleanup) > released + 1e-6:
        raise ValueError("supervisor cleanup exceeds measured duration")
    if match is not None:
        if status != "NORMAL" or type(match) is not int or not 0 <= match < 2**63:
            raise ValueError("invalid native match time")
        match /= 1_000_000_000
        if match > released - (cleanup or 0) + 1e-6:
            raise ValueError("native match exceeds release window")
    peak = process["largestChildMaxRssKiB"]
    if peak is not None and (type(peak) is not int or peak < 0):
        raise ValueError("invalid peak RSS")
    return {"wall": elapsed, "startup": startup, "peak": peak, "status": status,
            "prep": prep, "cleanup": cleanup, "match": match,
            "cpu": seconds(process["userCpuSeconds"]) + seconds(process["systemCpuSeconds"]),
            "timeoutClock": "game" if game else "wall" if wall else None}


def observed_costs(rows):
    return {"observedProcesses": len(rows),
            "statuses": dict(Counter(r["status"] for r in rows)),
            "timeoutClocks": dict(Counter(r["timeoutClock"] for r in rows if r["timeoutClock"])),
            "totalLaunchToReapSeconds": math.fsum(r["wall"] for r in rows),
            "totalChildCpuSeconds": math.fsum(r["cpu"] for r in rows),
            "launchToReapSeconds": distribution(r["wall"] for r in rows),
            "normalLaunchToReapSeconds": distribution(r["wall"] for r in rows if r["status"] == "NORMAL"),
            "normalReleaseToReapSeconds": distribution(r["wall"] - r["startup"] for r in rows
                                                       if r["status"] == "NORMAL"),
            "slotPreparationSeconds": distribution(r["prep"] for r in rows),
            "nativeMatchSeconds": distribution(r["match"] for r in rows),
            "supervisorCleanupSeconds": distribution(r["cleanup"] for r in rows),
            "launchToGameSeconds": distribution(r["startup"] for r in rows),
            "childCpuSeconds": distribution(r["cpu"] for r in rows),
            "largestChildMaxRssKiB": distribution(r["peak"] for r in rows)}


def summarize(plan, runs):
    schedule = build_schedule(plan)
    attempts = parent_attempts(schedule, runs)
    arms = {}
    for arm in ("control", "candidate"):
        statuses = Counter()
        groups = {}
        for slot in schedule["slots"]:
            if slot["arm"] != arm:
                continue
            receipt = attempts.get(slot["id"])
            if receipt is None:
                statuses["MISSING_RECEIPT"] += 1
                continue
            status = receipt["result"]["status"]
            statuses[status] += 1
            process = receipt.get("process")
            if process is None:
                if status not in ("UNSTARTED", "SUPERVISOR_FAILURE"):
                    raise ValueError(f"{slot['id']}: missing process evidence")
                continue
            if not isinstance(process, dict):
                raise ValueError("invalid process evidence")
            host = process.get("host")
            if host is not None and not isinstance(host, dict):
                raise ValueError("invalid host evidence")
            _, rows = groups.setdefault(digest(host), (host, []))
            rows.append(measurement(process, status))
        assigned = statuses.total()
        observed = sum(len(rows) for _, rows in groups.values())
        arms[arm] = {"assigned": assigned, "completed": statuses["NORMAL"],
                     "completionRate": statuses["NORMAL"] / assigned, "statuses": dict(statuses),
                     "withoutProcessEvidence": assigned - observed,
                     "byHostView": [{"host": host, **observed_costs(rows)} for host, rows in groups.values()]}
    return {"version": "COMMANDER_RESOURCE_REPORT_V1", "planDigest": schedule["planDigest"],
            "partition": plan["partition"], "condition": plan["condition"], "arms": arms}


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("plan", type=Path)
    parser.add_argument("runs", type=Path)
    args = parser.parse_args()
    try:
        print(json.dumps(summarize(load_json(args.plan), args.runs), indent=2, allow_nan=False))
    except (KeyError, TypeError, ValueError, OSError, OverflowError) as error:
        parser.exit(2, f"{error}\n")


if __name__ == "__main__":
    main()
