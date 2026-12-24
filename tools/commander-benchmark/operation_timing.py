"""V11 measurements between existing guarded picker checks on completed attempts."""
from collections import defaultdict

from resource_report import distribution

MAX_CHECKS = 256
PAIRS = {"AFTER_" + name: "BEFORE_" + name
         for name in ("REVALIDATE", "COPY", "APPLY", "RESOLVE", "ADVANCE", "SCORE")}
PAIRS.update(AFTER_SHUFFLE="AFTER_COPY", AFTER_TARGET="AFTER_REVALIDATE",
             AFTER_CHOICE="PRIORITY", AFTER_PLAY="AFTER_CHOICE")
REQUIRED_END = {start: end for end, start in PAIRS.items()
                if start.startswith("BEFORE_") or start in ("PRIORITY", "AFTER_COPY")}


def validate(call, attempt, index, sites):
    work = attempt["work"]
    checks, truncated, stop = work["checks"], work["checksTruncated"], work["stopSite"]
    if (not isinstance(checks, list) or not 0 < len(checks) <= MAX_CHECKS
            or type(truncated) is not bool or (truncated and len(checks) != MAX_CHECKS)):
        raise ValueError("invalid operation check count")
    previous, offset = None, 0
    priorities = []
    plays = 0
    copied = False
    for i, check in enumerate(checks):
        if not isinstance(check, dict) or check.keys() != {"site", "offsetNanos", "workerTimeouts"}:
            raise ValueError("invalid operation fields")
        site, at, waits = check["site"], check["offsetNanos"], check["workerTimeouts"]
        last = i == len(checks) - 1 and not truncated
        if (not isinstance(site, str) or site not in sites
                or (i == 0) != (site == "BEFORE_REVALIDATE")
                or (site in PAIRS and previous != PAIRS[site])
                or (previous in REQUIRED_END and site != REQUIRED_END[previous]
                    and (site != "CLEANUP" or attempt["scored"]))
                or type(at) is not int or not offset <= at <= attempt["nanos"]
                or (site == "CLEANUP" and (not last or at != attempt["nanos"]))
                or (last and site != (stop or "CLEANUP"))
                or (work["startOffsetNanos"] + at > call["limitNanos"]) != (last and stop is not None)):
            raise ValueError("operation order or time disagrees with picker stop")
        if (type(waits) is not int or not 0 <= waits < 2**63
                or (waits and previous != "PRIORITY")):
            raise ValueError("worker timeout outside a copied choice")
        if site == "BEFORE_COPY":
            if previous not in ("AFTER_REVALIDATE", "AFTER_TARGET"):
                raise ValueError("invalid copy start")
        elif site == "AFTER_SHUFFLE":
            copied = True
        elif not copied and site not in ("BEFORE_REVALIDATE", "AFTER_REVALIDATE", "AFTER_TARGET",
                                        "AFTER_COPY", "CLEANUP"):
            raise ValueError("operation before copy setup")
        if site == "PRIORITY":
            priorities.append(at)
        if site == "AFTER_PLAY":
            plays += 1
        previous, offset = site, at
    if attempt["scored"] and not copied:
        raise ValueError("scored attempt missing copy setup")
    expected = work["choices"] + int(stop == "PRIORITY")
    if (len(priorities) > expected or plays > work["submissions"]
            or (not truncated and (len(priorities) != expected
                                   or work["submissions"] - plays > int(not attempt["scored"])))):
        raise ValueError("operation checks disagree with choice counts")
    if index == 0 and priorities and not truncated:
        stages = call["stages"]
        gap = priorities[-1] - priorities[-2] if len(priorities) > 1 else None
        if priorities[-1] != stages["lastCheckNanos"] or gap != stages["previousGapNanos"]:
            raise ValueError("operation timing disagrees with first rollout checks")


def rollout_caller(mode, site, seen_score, advances):
    """Infer the requesting path from FlatMonteCarloPicker, never the phase actually reached.

    Count prior advances since the last score. MAIN enters withOpponentTurn only after
    scoring its own position. RESPOND also scores before advancing, for held mana.
    """
    if site == "AFTER_CHOICE":
        if mode == "MAIN":
            if seen_score and advances in (1, 2):
                return "opponentChoice"
            if not seen_score and advances <= 1:
                return "mainChoice"
        if mode == "RESPOND" and not seen_score and not advances:
            return "responseChoice"
        if mode == "END_STEP" and not seen_score and advances in (1, 2):
            return "nextTurnChoice"
        if mode in ("ATTACK", "BLOCKED") and not seen_score and advances == 1:
            return "combatChoice"
        return "unknownChoice"
    if mode == "MAIN":
        if not seen_score and not advances:
            return "mainToMain2"
        if seen_score and advances in (0, 1):
            return "lookaheadToMain1" if not advances else "opponentToMain2"
    if mode == "RESPOND" and seen_score and not advances:
        return "responseToEnd"
    if mode == "END_STEP" and not seen_score and advances in (0, 1):
        return "endStepToMain1" if not advances else "nextTurnToMain2"
    if mode in ("ATTACK", "BLOCKED") and not seen_score and not advances:
        return "combatToMain2"
    return "unknownAdvance"


def caller_summary(intervals):
    return dict(durationNanos=distribution(duration for duration, _, _ in intervals),
                elapsedNanos=sum(duration for duration, _, _ in intervals),
                lateChecks=sum(late > 0 for _, late, _ in intervals),
                limitExcessNanos=sum(late for _, late, _ in intervals),
                turnExcessNanos=sum(excess for _, _, excess in intervals))


def summarize(calls):
    durations = defaultdict(list)
    callers = defaultdict(list)
    crossings, waits = [], []
    truncated = 0
    for number, call in enumerate(calls, 1):
        for attempt in call["evidence"]["attempts"]:
            work = attempt["work"]
            if work["checksTruncated"]:
                truncated += 1
                continue
            location = dict(call=number, turn=call["turn"], seat=call["seat"], mode=call["mode"],
                            route=call["disposition"]["route"], round=attempt["round"],
                            candidate=attempt["candidate"])
            previous, start = None, work["startOffsetNanos"]
            choice = advances = 0
            seen_score = False
            for check in work["checks"]:
                end = work["startOffsetNanos"] + check["offsetNanos"]
                site = check["site"]
                if site == "PRIORITY":
                    choice += 1
                if site in PAIRS:
                    durations[site].append(end - start)
                if site == "AFTER_SCORE":
                    seen_score, advances = True, 0
                if site in ("AFTER_ADVANCE", "AFTER_CHOICE"):
                    caller = rollout_caller(call["mode"], site, seen_score, advances)
                    callers[caller].append((end - start, max(0, end - call["limitNanos"]),
                                            max(0, end - call["turnClock"]["remainingNanos"])))
                    if site == "AFTER_ADVANCE":
                        advances += 1
                if check["workerTimeouts"]:
                    waits.append(dict(location, choice=choice, count=check["workerTimeouts"],
                                      startNanos=start, endNanos=end, returned=site == "AFTER_CHOICE"))
                if end > call["limitNanos"]:
                    crossings.append(dict(location, previousSite=previous, stopSite=site, startNanos=start,
                                          endNanos=end, limitNanos=call["limitNanos"],
                                          afterStopNanos=attempt["nanos"] - check["offsetNanos"]))
                previous, start = site, end
    return dict(truncatedCalls=sum(c["evidence"]["truncated"] for c in calls),
                excludedAttempts=truncated, interruptedCalls=sum(c["reason"] in ("deadline", "error") for c in calls),
                durationNanos={key: distribution(values) for key, values in durations.items()},
                byCaller={name: caller_summary(rows) for name, rows in callers.items()},
                crossings=crossings, workerTimeouts=waits)
