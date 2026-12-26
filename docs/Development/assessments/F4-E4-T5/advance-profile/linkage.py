"""Link verified V11/V12 checks to advance markers within one game."""
from collections import Counter, defaultdict, deque
from typing import NamedTuple

from check import Marker, matched_intervals


class Advance(NamedTuple):
    turn: int
    seat: int
    call: int
    round: int
    candidate: int
    ordinal: int


def anchors(calls):
    """Input is progress_report's validated calls. Its turn is the one that just ended."""
    counts = Counter()
    lookup = {}
    for call in calls:
        turn, seat = call["turn"], call["seat"]
        counts[turn, seat] += 1
        for attempt in call["evidence"]["attempts"]:
            work = attempt["work"]
            if work["checksTruncated"]:
                raise ValueError("truncated advance evidence")
            ordinal = 0
            opened = None
            for check in work["checks"]:
                site = check["site"]
                if site == "BEFORE_ADVANCE":
                    if opened is not None:
                        raise ValueError("unclosed advance")
                    ordinal += 1
                    opened = Advance(turn, seat, counts[turn, seat], attempt["round"],
                                     attempt["candidate"], ordinal)
                    direction = "open"
                elif site == "AFTER_ADVANCE":
                    if opened is None:
                        raise ValueError("missing advance start")
                    direction = "close"
                elif opened is not None:
                    raise ValueError("incomplete advance")
                else:
                    continue
                key = turn, direction, check["offsetNanos"]
                if key in lookup:
                    raise ValueError("ambiguous progress offset within turn")
                lookup[key] = opened
                if direction == "close":
                    opened = None
            if opened is not None:
                raise ValueError("unclosed advance")
    return lookup


class Turn(NamedTuple):
    number: int
    start: int  # End of opening clock bracket
    end: int    # Beginning of next clock bracket


def link(lookup, turns, markers: list[Marker], loss=False):
    """Require independently verified turn windows and full coverage of both sources."""
    if loss:
        raise ValueError("JFR data loss")
    for i, turn in enumerate(turns):
        if turn.number != i + 1 or turn.start >= turn.end or (i and turns[i - 1].end > turn.start):
            raise ValueError("invalid turn window")
    pending = dict(lookup)
    order = defaultdict(deque)
    for key, identity in lookup.items():
        order[identity.turn, identity.seat].append(key)
    matched = {}
    current = None
    index = 0
    previous_end = None
    for marker in sorted(markers):
        while index < len(turns) and turns[index].end <= marker.begin:
            index += 1
        if (index == len(turns) or not turns[index].start < marker.begin <= marker.end < turns[index].end
                or previous_end is not None and previous_end > marker.begin):
            raise ValueError("ambiguous clock brackets")
        previous_end = marker.end
        key = turns[index].number, marker.direction, marker.offset
        identity = pending.pop(key, None)
        if identity is None:
            raise ValueError("unmatched or duplicate marker")
        if order[identity.turn, identity.seat].popleft() != key:
            raise ValueError("reordered seat markers")
        if marker.direction == "open" and current is None:
            current = identity, marker
        elif marker.direction == "close" and current and current[0] == identity:
            first = current[1]
            expected = [(first.thread, "open", first.offset), (first.thread, "close", marker.offset)]
            matched_intervals(expected, [first, marker], [], False)
            if identity in matched:
                raise ValueError("duplicate advance identity")
            matched[identity] = first, marker
            current = None
        else:
            raise ValueError("crossed advance markers")
    if pending or current:
        raise ValueError("missing advance markers")
    return matched
