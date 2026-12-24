"""Reconcile V5 controller dispositions without interpreting a play as a resolution."""
from collections import Counter

from turn_clock import MINIMUM_NANOS

PRIORITY = {
    "BYPASS", "INELIGIBLE", "FORCED", "TRIPPED", "AI_TIMEOUT", "ERROR",
    "MAIN_PAUSED", "REACTIVE_PAUSED", "LAND_PAUSED", "LAND_INELIGIBLE",
    "MAIN_BUDGET", "REACTIVE_BUDGET", "LAND_BUDGET", "REACTIVE_DISABLED", "LAND_DISABLED",
    "EMPTY", "GUARD", "MAIN_SINGLE", "LAND_SINGLE", "LAND_NO_ALTERNATIVE",
}
MINIMUM_SKIPS = {route + "_MINIMUM" for route in ("LAND", "MAIN", "BLOCKED", "RESPOND", "END_STEP")}
ATTACK = {"INELIGIBLE", "DISABLED", "PAUSE_GATE", "BUDGET"}
PLAYS = {"SUCCEEDED", "FAILED", "ERROR", "UNOBSERVED"}
SELECTED = {"SAME_ABILITY", "OTHER_ABILITY"}


def counts(values, reasons):
    if (not isinstance(values, dict) or values.keys() - reasons
            or any(type(n) is not int or not 0 < n < 2**63 for n in values.values())):
        raise ValueError("invalid bypass counters")
    return values


def reconcile(data, calls, priority_delta, total, *, minimum=False):
    if not isinstance(data, dict) or data.keys() != {"prioritySkips", "attackSkips", "returns"}:
        raise ValueError("unexpected availability fields")
    priority = counts(data["prioritySkips"], PRIORITY | MINIMUM_SKIPS if minimum else PRIORITY)
    attack = counts(data["attackSkips"], ATTACK | {"MINIMUM"} if minimum else ATTACK)
    declined = {route.removesuffix("_MINIMUM"): n for route, n in priority.items() if route in MINIMUM_SKIPS}
    if "MINIMUM" in attack:
        declined["ATTACK"] = attack["MINIMUM"]
    if declined:
        # The registered benchmark starts every seat-turn above the floor.
        # After falling below it, no further debit can occur until the reset.
        if not calls:
            raise ValueError("minimum bypass without a prior charge")
        clock = calls[-1]["turnClock"]
        remaining = clock["remainingNanos"] - clock["chargedNanos"]
        if not 0 < remaining < MINIMUM_NANOS:
            raise ValueError("minimum bypass disagrees with turn balance")
        total.setdefault("minimumByTurn", []).append(
            dict(turn=calls[-1]["turn"], remainingNanos=remaining, declined=declined))
    rows = data["returns"]
    if not isinstance(rows, list) or len(rows) != len(calls):
        raise ValueError("missing search dispositions")
    if sum(priority.values()) + sum(c["mode"] != "ATTACK" for c in calls) != priority_delta:
        raise ValueError("availability disagrees with priority entries")
    for row, call in zip(rows, calls):
        if not isinstance(row, dict) or row.keys() != {"route", "selection", "play"}:
            raise ValueError("unexpected search disposition")
        route, choice, play = row["route"], row["selection"], row["play"]
        if (route != call["mode"] and not (route == "LAND" and call["mode"] == "MAIN")
                or play not in PLAYS or (choice not in SELECTED and play != "UNOBSERVED")
                or (route == "ATTACK" and choice != "UNOBSERVED")
                or (route != "ATTACK" and choice not in SELECTED | {"PASS", "DROPPED", "AI_TIMEOUT", "ERROR"})
                or (call["reason"] == "hold" and choice in {"SAME_ABILITY", "DROPPED"})
                or (call["reason"] in {"override", "target-override", "wins"} and choice == "PASS")):
            raise ValueError("inconsistent search disposition")
        call["disposition"] = row
        total["routes"][route] += 1
        total["selections"][choice] += 1
        if choice in SELECTED:
            total["plays"][play] += 1
    total["prioritySkips"].update(priority)
    total["attackSkips"].update(attack)


def seat_totals():
    return {key: Counter() for key in ("prioritySkips", "attackSkips", "routes", "selections", "plays")}
