"""Offline ST73h accounting for one closed original-game turn. No file format implied."""
from collections import Counter
from dataclasses import dataclass

PHASES = frozenset("""UNTAP UPKEEP DRAW MAIN1 COMBAT_BEGIN COMBAT_DECLARE_ATTACKERS
COMBAT_DECLARE_BLOCKERS COMBAT_FIRST_STRIKE_DAMAGE COMBAT_DAMAGE COMBAT_END MAIN2
END_OF_TURN CLEANUP""".split())
SEATED = {"priority", "play", "land"}
ACTIONS = SEATED | {"state", "stack", "attack", "block"}
COMBAT = {"attack": "COMBAT_DECLARE_ATTACKERS", "block": "COMBAT_DECLARE_BLOCKERS"}


@dataclass(frozen=True)
class Turn:
    game: str
    number: int
    thread: int


@dataclass(frozen=True)
class Boundary:
    owner: Turn
    ordinal: int
    nanos: int
    kind: str
    name: str = ""
    seat: int = 0


def account(owner, start, end, priorities, events):
    """Use match-relative progress clocks and per-seat deltas as independent controls."""
    if (not owner.game or any(type(v) is not int or v <= 0 for v in (owner.number, owner.thread))
            or len(priorities) != 4 or any(type(v) is not int or v < 0 for v in (start, end, *priorities))
            or start > end):
        raise ValueError("invalid progress controls")
    phases = [["transition", 0]]
    totals = Counter()
    calls = [0] * 4
    priority_time = [0] * 4
    stack = []
    prior = start
    closed = False
    land = 0
    for i, edge in enumerate(events):
        if (closed or edge.owner != owner or type(edge.ordinal) is not int or edge.ordinal != i
                or type(edge.nanos) is not int or not prior <= edge.nanos <= end or type(edge.seat) is not int):
            raise ValueError("foreign, missing or disordered boundary")
        delta = edge.nanos - prior
        prior = edge.nanos
        phases[-1][1] += delta
        totals[stack[0][0] if stack else "residual"] += delta
        if stack and stack[0][0] == "priority":
            priority_time[stack[0][1] - 1] += delta
        if stack and stack[-1][0] == "land":
            land += delta
        if i == 0:
            if (edge.kind, edge.nanos, edge.name, edge.seat) != ("start", start, "", 0):
                raise ValueError("missing turn opening")
        elif edge.kind == "end":
            if stack or edge.nanos != end or edge.name or edge.seat:
                raise ValueError("unclosed action or wrong closing clock")
            closed = True
        elif edge.kind == "phase":
            if stack or edge.name not in PHASES or edge.seat:
                raise ValueError("invalid phase boundary")
            phases.append([edge.name, 0])
        elif edge.kind == "enter":
            if edge.name not in ACTIONS or len(phases) == 1:
                raise ValueError("unrecognized action or no phase")
            if edge.name in SEATED:
                if not 1 <= edge.seat <= 4:
                    raise ValueError("invalid acting seat")
            elif edge.seat != 0:
                raise ValueError("unexpected seat")
            if edge.name == "land":
                if stack != [("priority", edge.seat)]:
                    raise ValueError("land choice outside owning priority")
            elif stack:
                raise ValueError("overlapping outer actions")
            if edge.name in COMBAT and phases[-1][0] != COMBAT[edge.name]:
                raise ValueError("declaration in wrong phase")
            if edge.name == "priority":
                calls[edge.seat - 1] += 1
            stack.append((edge.name, edge.seat))
        elif edge.kind == "exit":
            if not stack or stack.pop() != (edge.name, edge.seat):
                raise ValueError("unmatched completion")
        else:
            raise ValueError("unknown or interrupted boundary")
    if closed and len(phases) == 1:
        raise ValueError("no observed phase")
    if not closed or calls != list(priorities):
        raise ValueError("missing close or priority mismatch")
    if sum(totals.values()) != end - start or sum(v for _, v in phases) != end - start:
        raise ValueError("duration mismatch")
    return dict(phases=phases, activity=dict(totals), landWithinPriority=land,
                priorityNanosBySeat=priority_time)
