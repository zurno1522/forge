"""Account for per-call picker observations between original-game progress snapshots."""
from collections import Counter

import picker_evidence
import rollout_stages
import search_work
import turn_clock
from resource_report import distribution

FIELDS = {"mode", "requestedNanos", "budgetNanos", "limitNanos", "buildNanos", "firstNanos",
          "firstStatus", "checkNanos", "gate", "reason", "rollouts", "decided"}
FIRST = {"SCORED", "REVALIDATION_FAILED", "TARGET_FAILED", "NO_SCORE", "ROLLOUT_LIMIT", "ERROR"}


def measure(call, *, staged=False, evidence=False, work=False, clock=None):
    """Reconstruct the second-candidate projection from the picker's actual clock readings."""
    fields = FIELDS | {"stages"} if staged else FIELDS
    if work and not (staged and evidence):
        raise ValueError("work requires stages and evidence")
    if evidence:
        fields = fields | {"evidence"}
    if clock is not None:
        if not work:
            raise ValueError("clock requires work observations")
        fields = fields | {"turnClock"}
    first_statuses = FIRST | {"AI_DEADLINE"} if staged else FIRST
    workload = clock in turn_clock.WORKLOAD
    pair = clock in turn_clock.PAIR and isinstance(call, dict) and "firstLimitNanos" in call
    if pair:
        fields = fields | {"firstLimitNanos"}
    guarded = clock == "guarded" or clock in turn_clock.OPERATIONS or clock in turn_clock.PAIR
    if guarded:
        first_statuses = first_statuses | {"BOUNDARY_LIMIT"}
    if (not isinstance(call, dict) or call.keys() != fields
            or call["mode"] not in {"MAIN", "ATTACK", "RESPOND", "END_STEP", "BLOCKED"}
            or type(call["decided"]) is not bool or not isinstance(call["reason"], str)):
        raise ValueError("invalid picker observation")
    for key, value in call.items():
        if key.endswith("Nanos") or key == "rollouts":
            if value is None and key not in ("rollouts", "requestedNanos"):
                continue
            if type(value) is not int or not 0 <= value < 2**63:
                raise ValueError("invalid picker duration or rollout count")
    budget, limit = call["budgetNanos"], call["limitNanos"]
    build, first, check = call["buildNanos"], call["firstNanos"], call["checkNanos"]
    gate = call["gate"]
    expected = 2 * budget if budget else None
    if clock is not None:
        expected = turn_clock.expected_limit(call, clock, budget)
    if (budget is not None and (build is None or budget > call["requestedNanos"])
            or limit != expected
            or (first is None and call["firstStatus"] is not None)
            or (first is not None and (build is None or (limit is None and not workload) or call["firstStatus"] not in first_statuses))
            or (first is None and call["rollouts"])
            or (call["decided"] and not call["rollouts"])):
        raise ValueError("inconsistent picker budget or first attempt")
    if (gate == "BOUNDARY" and (not guarded or call["rollouts"] != 1
                                 or call["firstStatus"] not in ("ROLLOUT_LIMIT", "BOUNDARY_LIMIT", "ERROR"))):
        raise ValueError("invalid boundary stop")
    if ((gate in {"TIME", "MEMORY", "MEMORY_BEFORE_FIRST", "BOUNDARY"}) != (call["reason"] == "too-slow")
            or (gate == "MEMORY_BEFORE_FIRST" and (first is not None or (limit is None and not workload)))
            or (gate in {"TIME", "MEMORY"} and call["rollouts"] != 1)
            or (call["reason"] == "too-slow" and call["decided"])):
        raise ValueError("inconsistent picker stop")
    result = dict(call, projectedNanos=None, remainingNanos=None, marginNanos=None)
    if check is None:
        if gate not in {"NOT_REACHED", "MEMORY_BEFORE_FIRST", "BOUNDARY"} or call["rollouts"] > 1:
            raise ValueError("missing second candidate check")
    else:
        if first is None or check < build + first or gate not in {"TIME", "MEMORY", "ALLOWED"}:
            raise ValueError("inconsistent second candidate check")
        projected = check + first
        refused = limit is not None and projected > limit
        if pair and clock != "projected" and limit is not None:
            refused = check >= limit
        if refused != (gate == "TIME"):
            raise ValueError("second candidate projection contradicts stop")
        result["projectedNanos"] = projected
        if limit is not None:
            result.update(remainingNanos=limit - check, marginNanos=limit - projected)
    if pair and (first is None or limit is None or type(call["firstLimitNanos"]) is not int):
        raise ValueError("missing first-pair timing")
    if staged:
        rollout_stages.validate(call)
    if evidence:
        result["comparison"], result["pairedRounds"] = picker_evidence.classify(call, work=work, pair=pair)
        if pair:
            offset = call["stages"]["startOffsetNanos"]
            cutoff = limit if clock == "projected" else offset + (limit - offset) // 2
            if cutoff <= offset or cutoff != call["firstLimitNanos"]:
                raise ValueError("incorrect first-pair deadline")
        if work:
            search_work.validate(call, guarded=guarded, operations=clock in turn_clock.OPERATIONS,
                                 research=clock in turn_clock.RESEARCH)
            if pair and clock == "shortpair":
                data = call["evidence"]
                cap = data["playCap"]
                if cap not in (0, 1) or any(a["work"]["choices"] > cap for a in data["attempts"]):
                    raise ValueError("short pair exceeded shared follow-up cap")
    return result


def minimum_elapsed(observed, work, evidence):
    # The check includes build and first attempt. The projected second attempt need never run.
    minimum = 0
    for call in observed:
        if work and len(call["evidence"]["attempts"]) > 1:
            last = call["evidence"]["attempts"][-1]
            minimum += last["work"]["startOffsetNanos"] + last["nanos"]
            continue
        if call["checkNanos"] is not None:
            minimum += call["checkNanos"]
        else:
            start = call["stages"]["startOffsetNanos"] if call.get("stages") else call["buildNanos"]
            minimum += (start or 0) + (call["firstNanos"] or 0)
        if evidence:
            minimum += sum(a["nanos"] for a in call["evidence"]["attempts"][1:])
    return minimum


def interval(row, previous, totals, turn, elapsed, *, staged=False, evidence=False, work=False, clock=None):
    """The cumulative seat counters must equal the previous counters plus exactly these returns."""
    calls = row["pickerCalls"]
    if not isinstance(calls, list):
        raise ValueError("missing picker observations")
    observed = [dict(measure(call, staged=staged, evidence=evidence, work=work, clock=clock),
                     seat=row["seat"], turn=turn) for call in calls]
    minimum = turn_clock.reconcile(observed, clock) if clock is not None else minimum_elapsed(observed, work, evidence)
    if minimum > elapsed:
        raise ValueError("picker observations exceed turn interval")
    reasons = Counter(call["reason"] for call in observed)
    increments = {"returned": len(calls), "rollouts": sum(call["rollouts"] for call in observed),
                  "decidedByRollouts": sum(call["decided"] for call in observed)}
    increments.update({"reason:" + reason: n for reason, n in reasons.items()})
    keys = increments.keys() | {k for k in totals if k.startswith("reason:")}
    if any(totals.get(k, 0) != previous.get(k, 0) + increments.get(k, 0) for k in keys):
        raise ValueError("picker observations disagree with cumulative search counters")
    return observed


def summarize_calls(calls):
    return {"calls": calls, "gates": dict(Counter(c["gate"] for c in calls)),
            "firstStatuses": dict(Counter(c["firstStatus"] for c in calls if c["firstStatus"] is not None)),
            "durations": {key: distribution(c[key] for c in calls)
                          for key in ("buildNanos", "firstNanos", "budgetNanos", "limitNanos", "checkNanos",
                                      "projectedNanos", "remainingNanos", "marginNanos")}}
