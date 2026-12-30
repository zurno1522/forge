"""Export per-call comparison depth from one verified matched candidate game."""
import argparse
import csv
import sys
from collections import Counter

from research_report import observations, pair_end

FIELDS = ("assignment", "turn", "call", "route", "candidates", "selected", "reason", "comparison",
          "pairedRounds", "fullRounds", "firstTwoNanos", "firstSelectedComparisonNanos",
          "firstFullRoundNanos", "elapsedNanos", "extensionMs", "unscoredObserved", "truncated")


def depth(call):
    """Use the validated attempt order. Each candidate's scores start at round zero without gaps."""
    evidence = call["evidence"]
    width, selected = evidence["candidates"], evidence["selected"]
    scores = Counter()
    first = {}
    missed = 0
    for attempt in evidence["attempts"]:
        if not attempt["scored"]:
            missed += 1
            continue
        index = attempt["candidate"]
        scores[index] += 1
        if attempt["round"] == 0:
            first[index] = attempt["work"]["startOffsetNanos"] + attempt["nanos"]

    full = first_full = chosen = None
    if width and len(first) == width:
        first_full = max(first.values())
    if width and not evidence["truncated"]:
        full = min(scores.values()) if len(scores) == width else 0
    if selected is not None and 0 in first:
        # When the heuristic survives, compare with index one just as pair_end does.
        chosen = first.get(selected or 1)
    return dict(turn=call["turn"], route=call["disposition"]["route"], candidates=width, selected=selected,
                reason=call["reason"], comparison=call["comparison"], pairedRounds=call["pairedRounds"],
                fullRounds=full, firstTwoNanos=pair_end(call), firstSelectedComparisonNanos=chosen,
                firstFullRoundNanos=first_full, elapsedNanos=call["turnClock"]["elapsedNanos"],
                extensionMs=6000 if call["mode"] == "END_STEP" else 3000,
                unscoredObserved=missed, truncated=evidence["truncated"])


def write_game(root, assignment, stream):
    _, _, _, games, complete, matched = observations([(root, assignment + "/candidate")])
    if not matched or len(complete) != 1 or games[0]["status"] != "NORMAL":
        raise ValueError("expected one verified matched candidate game")
    _, timing = complete[0]
    writer = csv.DictWriter(stream, fieldnames=FIELDS, lineterminator="\n")
    writer.writeheader()
    for index, call in enumerate(timing["calls"], 1):
        writer.writerow(dict(assignment=assignment, call=index, **depth(call)))


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("root")
    parser.add_argument("assignment", metavar="BLOCK/ROTATION")
    args = parser.parse_args()
    try:
        write_game(args.root, args.assignment, sys.stdout)
    except (OSError, KeyError, ValueError, TypeError, AttributeError, OverflowError) as error:
        parser.exit(2, f"Depth review stopped: {error}\n")
