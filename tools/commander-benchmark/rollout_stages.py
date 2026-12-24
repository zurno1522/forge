"""Check first-attempt stage clocks and aggregate attempts with the same outcome."""
from collections import Counter

STAGES = ("REVALIDATE", "TARGET", "SETUP", "COPY", "SHUFFLE", "APPLY", "FOLLOW_UP", "SCORE", "CLEANUP")
FIELDS = {"nanos", "startOffsetNanos", "transitions", "checks", "lastCheckSite", "lastCheckNanos",
          "previousGapNanos", "lateByNanos", "interruptedStage"}


def count(value):
    if type(value) is not int or not 0 <= value < 2**63:
        raise ValueError("invalid rollout stage count or duration")
    return value


def validate(call):
    data, first, status = call["stages"], call["firstNanos"], call["firstStatus"]
    if first is None:
        if data is not None:
            raise ValueError("stages without a first attempt")
        return
    if not isinstance(data, dict) or data.keys() != FIELDS:
        raise ValueError("missing or unknown rollout stage fields")
    times = data["nanos"]
    if (not isinstance(times, dict) or set(times) != set(STAGES)
            or sum(count(n) for n in times.values()) != first):
        raise ValueError("rollout stages disagree with first attempt")
    start = count(data["startOffsetNanos"])
    if start < call["buildNanos"] or (call["checkNanos"] is not None and start + first > call["checkNanos"]):
        raise ValueError("rollout stages outside picker interval")
    if count(data["transitions"]) + 1 < sum(n > 0 for n in times.values()):
        raise ValueError("too few stage transitions")
    interrupted = data["interruptedStage"]
    if interrupted is not None:
        if (interrupted not in STAGES or status not in ("AI_DEADLINE", "ERROR")
                or call["reason"] != ("deadline" if status == "AI_DEADLINE" else "error")
                or call["rollouts"] or call["gate"] != "NOT_REACHED"):
            raise ValueError("inconsistent interrupted stage")
    elif status == "AI_DEADLINE":
        raise ValueError("missing AI interruption stage")

    checks = count(data["checks"])
    site, at, gap, late = (data[key] for key in ("lastCheckSite", "lastCheckNanos", "previousGapNanos", "lateByNanos"))
    if not checks:
        if any(v is not None for v in (site, at, gap, late)) or status == "ROLLOUT_LIMIT":
            raise ValueError("rollout deadline without a check")
        return
    if (site != ("RESPONSE" if call["mode"] == "RESPOND" else "PLAY_OUT")
            or count(at) > first or (checks == 1) != (gap is None)
            or (gap is not None and count(gap) > at)):
        raise ValueError("invalid rollout checkpoint")
    # Both check sites run only after applying the candidate. A recorded gap
    # must also place the preceding check inside the simulated follow-up.
    before = sum(times[name] for name in ("REVALIDATE", "TARGET", "SETUP", "COPY", "SHUFFLE", "APPLY"))
    if at - (gap or 0) < before or at > first - times["CLEANUP"]:
        raise ValueError("rollout checkpoint outside follow-up")
    cutoff = call.get("firstLimitNanos", call["limitNanos"])
    expected_late = 0 if cutoff is None else max(0, start + at - cutoff)
    if (count(late) != expected_late
            or bool(late) != (status == "ROLLOUT_LIMIT")
            or (gap is not None and gap < late)):
        raise ValueError("rollout deadline disagrees with measured check")


def summarize(calls):
    groups = {}
    for call in calls:
        data = call["stages"]
        if data is None:
            continue
        group = groups.setdefault(call["firstStatus"], {"attempts": 0, "firstNanos": 0, "nanos": Counter()})
        group["attempts"] += 1
        group["firstNanos"] += call["firstNanos"]
        group["nanos"].update(data["nanos"])
    return groups
