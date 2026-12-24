"""Measure work done in explicit simulated follow-up loops. No raw game objects or scores."""
from collections import Counter, defaultdict

from resource_report import distribution

FIELDS = {"startOffsetNanos", "loops", "choices", "passes", "submissions"}
MAX_LOOPS = {"MAIN": 4, "RESPOND": 1, "END_STEP": 2, "BLOCKED": 1, "ATTACK": 1}


def validate(call):
    evidence = call["evidence"]
    previous_end = 0
    for i, attempt in enumerate(evidence["attempts"]):
        data = attempt["work"]
        if (not isinstance(data, dict) or data.keys() != FIELDS
                or any(type(n) is not int or not 0 <= n < 2**63 for n in data.values())):
            raise ValueError("invalid follow-up work")
        offset, loops, choices = data["startOffsetNanos"], data["loops"], data["choices"]
        passes, submitted = data["passes"], data["submissions"]
        # An exception can leave the final chooser without a return.
        missing = choices - passes - submitted
        cap = evidence["playCap"]
        if call["mode"] == "RESPOND":
            cap = min(3, cap)
        if (loops > MAX_LOOPS[call["mode"]] or choices > loops * cap or passes > loops
                or missing not in (0, 1) or (missing and (attempt["scored"] or passes == loops))):
            raise ValueError("inconsistent follow-up choices")
        if not i:
            stages = call["stages"]
            if (offset != stages["startOffsetNanos"]
                    or choices != stages["checks"] - int(bool(stages["lateByNanos"]))):
                raise ValueError("first attempt disagrees with measured checkpoints")
        if offset < previous_end or (i == 1 and offset < call["checkNanos"]):
            raise ValueError("overlapping picker attempts")
        previous_end = offset + attempt["nanos"]


def summarize(calls):
    groups = defaultdict(list)
    for call in calls:
        for i, attempt in enumerate(call["evidence"]["attempts"]):
            if attempt["round"]:
                kind = "repeat"
            elif i == 0:
                kind = "baseline"
            elif i == 1:
                kind = "firstChallenger"
            else:
                kind = "additionalChallenger"
            groups[kind].append((call, attempt))
    result = {}
    for key, rows in groups.items():
        counts = Counter()
        past_limit = []
        late_scored = 0
        for call, attempt in rows:
            work = attempt["work"]
            for field in ("loops", "choices", "passes", "submissions"):
                counts[field] += work[field]
            excess = work["startOffsetNanos"] + attempt["nanos"] - call["limitNanos"]
            if excess > 0:
                past_limit.append(excess)
                late_scored += attempt["scored"]
        result[key] = dict(counts, attempts=len(rows), scored=sum(a["scored"] for _, a in rows),
                           durationNanos=distribution(a["nanos"] for _, a in rows),
                           pastLimitNanos=distribution(past_limit), scoredPastLimit=late_scored,
                           unscoredPastLimit=len(past_limit) - late_scored)
    return result
