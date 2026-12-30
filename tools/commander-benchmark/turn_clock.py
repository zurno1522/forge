"""Reconcile benchmark picker clocks independently of selection and game outcome."""
from collections import defaultdict

from resource_report import distribution

PAIR = ("projected", "carryover", "shortpair")
OPERATIONS = ("operations", "minimum200")
MINIMUM_NANOS = 200_000_000
BOUNDED = ("bounded", "guarded", *OPERATIONS, *PAIR)
WORKLOAD_V9 = ("workload", "workload90")
MATCHED = ("matched", "scans")
RESEARCH = ("research", *MATCHED)
WORKLOAD = (*WORKLOAD_V9, *RESEARCH)
FIELDS = {"turnBudgetNanos", "remainingNanos", "elapsedNanos", "chargedNanos"}


def expected_limit(call, policy, budget):
    clock = call["turnClock"]
    if (policy not in ("reference", *BOUNDED, *WORKLOAD) or not isinstance(clock, dict) or clock.keys() != FIELDS
            or any(type(n) is not int or not 0 <= n < 2**63 for n in clock.values())):
        raise ValueError("invalid turn clock")
    remaining = clock["remainingNanos"]
    elapsed, charged = clock["elapsedNanos"], clock["chargedNanos"]
    if policy in WORKLOAD:
        if (budget is not None or charged != elapsed or not clock["turnBudgetNanos"]
                or call["gate"] == "TIME" or call["firstStatus"] == "ROLLOUT_LIMIT"):
            raise ValueError("unexpected local time limit or incomplete workload measurement")
        return None
    if not 0 < remaining <= clock["turnBudgetNanos"] or charged > elapsed:
        raise ValueError("invalid turn balance or charge")
    if policy == "minimum200" and remaining < MINIMUM_NANOS:
        raise ValueError("picker entered below trial minimum")
    if policy in BOUNDED and (charged != elapsed or (budget or 0) > remaining):
        raise ValueError("bounded clock exceeded balance or lost elapsed time")
    if not budget:
        return None
    return min(2 * budget, remaining) if policy in BOUNDED else 2 * budget


def reconcile(calls, policy):
    """One controller, one global turn. No borrowing from another seat or the next turn."""
    if not calls:
        return 0
    allowance = calls[0]["turnClock"]["turnBudgetNanos"]
    spent = 0
    for call in calls:
        clock = call["turnClock"]
        if clock["turnBudgetNanos"] != allowance or clock["remainingNanos"] != max(0, allowance - spent):
            raise ValueError("turn balance disagrees with earlier charges")
        spent += clock["chargedNanos"]
        end = max(call["buildNanos"] or 0, call["checkNanos"] or 0)
        if call["stages"]:
            start = call["stages"]["startOffsetNanos"]
            if policy in BOUNDED and start >= call["limitNanos"]:
                raise ValueError("first rollout started past bounded deadline")
            end = max(end, start + call["firstNanos"])
        attempts = call["evidence"]["attempts"]
        if attempts:
            last = attempts[-1]
            end = max(end, last["work"]["startOffsetNanos"] + last["nanos"])
        if end > clock["elapsedNanos"]:
            raise ValueError("turn clock excludes observed picker work")
    return sum(c["turnClock"]["elapsedNanos"] for c in calls)


def check_profile(calls, properties, policy=None):
    """The benchmark uses one registered Default profile, without max or mobile overrides."""
    turn = int(properties["FLAT_MC_TURN_BUDGET_MS"]) * 1_000_000
    decision = int(properties["FLAT_MC_DECISION_BUDGET_MS"]) * 1_000_000
    for call in calls:
        clock = call["turnClock"]
        request = decision if policy in WORKLOAD else min(decision, clock["remainingNanos"])
        if call["mode"] == "END_STEP":
            request *= 2
        if clock["turnBudgetNanos"] != turn or call["requestedNanos"] != request:
            raise ValueError("turn clock disagrees with registered profile")


def summarize(calls, policy):
    turns = defaultdict(int)
    allowances = set()
    hard_excess = []
    above_balance = clipped = charged = 0
    for call in calls:
        clock = call["turnClock"]
        remaining, elapsed = clock["remainingNanos"], clock["elapsedNanos"]
        allowances.add(clock["turnBudgetNanos"])
        turns[call["seat"], call["turn"]] += elapsed
        charged += clock["chargedNanos"]
        limit = call["limitNanos"]
        if limit is not None:
            above_balance += limit > remaining
            clipped += limit < 2 * call["budgetNanos"]
            if elapsed > limit:
                hard_excess.append(elapsed - limit)
    if len(allowances) > 1:
        raise ValueError("unequal controller turn allowances")
    allowance = next(iter(allowances), None)
    if policy in WORKLOAD:
        # Interrupted and failed returns are observed cost, not completed search durations.
        return dict(policy=policy, nominalTurnBudgetNanos=allowance, seatTurns=len(turns),
                    elapsedNanos=sum(turns.values()), chargedNanos=charged,
                    calls=distribution(c["turnClock"]["elapsedNanos"] for c in calls),
                    recommendations=distribution(c["turnClock"]["elapsedNanos"] for c in calls if c["decided"]),
                    deadlines=sum(c["reason"] == "deadline" for c in calls),
                    pastNominalTurnBudget=sum(n > allowance for n in turns.values()))
    return dict(policy=policy, turnBudgetNanos=allowance, seatTurns=len(turns),
                elapsedNanos=sum(turns.values()), chargedNanos=charged,
                limitsAboveBalance=above_balance, clippedExtensions=clipped,
                pastHardLimitNanos=distribution(hard_excess),
                pastTurnBudgetNanos=distribution(n - allowance for n in turns.values() if n > allowance))
