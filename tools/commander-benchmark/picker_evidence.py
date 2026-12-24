"""Validate V4 picker observations and classify the evidence behind a recommendation."""
from collections import Counter, defaultdict

FIELDS = {"candidates", "playCap", "selected", "pruned", "attempts", "truncated"}
ATTEMPT = {"round", "candidate", "nanos", "scored"}
DECISIONS = {"hold", "kept-heuristic", "override", "target-override", "wins"}
FALLBACKS = {"single-candidate", "too-slow", "no-time", "low-memory", "heuristic-unsimulatable",
             "deadline", "error"}
MAX_ATTEMPTS = 256


def count(value):
    return type(value) is int and 0 <= value < 2**31


def classify(call, *, work=False, pair=False):
    """Use completed common rounds. A selection here does not establish execution."""
    data = call["evidence"]
    if not isinstance(data, dict) or data.keys() != FIELDS:
        raise ValueError("unexpected picker evidence fields")
    width, cap, selected = data["candidates"], data["playCap"], data["selected"]
    attempts, pruned, truncated = data["attempts"], data["pruned"], data["truncated"]
    reason = call["reason"]
    interrupted = reason in ("error", "deadline")
    reasons = DECISIONS | FALLBACKS
    if pair:
        reasons = reasons | {"challenger-unsimulatable"}
    if (reason not in reasons or call["decided"] != (reason in DECISIONS)
            or (selected is not None) != call["decided"]
            or (width is None and not interrupted) or (width is not None and not count(width))
            or (cap is not None and not count(cap))
            or not isinstance(attempts, list) or type(truncated) is not bool
            or len(attempts) > MAX_ATTEMPTS or (truncated and len(attempts) != MAX_ATTEMPTS)
            or not isinstance(pruned, list) or (pruned and (selected is None or truncated))):
        raise ValueError("invalid picker evidence")
    if (any(not count(i) or i >= (width or 0) for i in pruned)
            or len(pruned) != len(set(pruned))
            or (selected is not None and (not count(selected) or selected >= width))
            or (reason == "kept-heuristic" and selected != 0)
            or (reason in ("override", "target-override") and selected == 0)
            or (not interrupted and (width < 2) != (reason == "single-candidate"))
            or (attempts and ((width or 0) < 2 or cap is None))
            or (not interrupted and (len(attempts) != min(call["rollouts"], MAX_ATTEMPTS)
                                     or truncated != (call["rollouts"] > MAX_ATTEMPTS)))):
        raise ValueError("inconsistent picker evidence")
    scores = Counter()
    failed = set()
    previous = (-1, -1)
    fields = ATTEMPT | {"work"} if work else ATTEMPT
    for a in attempts:
        if not isinstance(a, dict) or a.keys() != fields:
            raise ValueError("unexpected attempt fields")
        r, c, nanos = a["round"], a["candidate"], a["nanos"]
        if (not count(r) or not count(c) or c >= width or type(nanos) is not int or not 0 <= nanos < 2**63
                or type(a["scored"]) is not bool or (r, c) <= previous
                or (r == 0 and c != previous[1] + 1) or c in failed or scores[c] != r):
            raise ValueError("invalid attempt order or cost")
        if r > previous[0] and r and len(scores.keys() - failed) < 2:
            raise ValueError("new round without two remaining candidates")
        previous = r, c
        if a["scored"]:
            scores[c] += 1
        else:
            failed.add(c)
    if (not interrupted and (bool(attempts) != (call["firstNanos"] is not None)
            or (len(attempts) >= 2) != (call["gate"] == "ALLOWED")
            or (reason == "heuristic-unsimulatable" and 0 not in failed and not truncated)
            or (reason in DECISIONS - {"wins"} and len(attempts) < 2))):
        raise ValueError("attempts disagree with picker outcome")
    if attempts and (attempts[0]["nanos"] != call["firstNanos"]
                     or attempts[0]["scored"] != (call["firstStatus"] == "SCORED")):
        raise ValueError("first attempt disagrees with evidence")
    if len(attempts) >= 2 and call["gate"] != "ALLOWED":
        raise ValueError("second attempt without admission")
    if pair:
        if (width != 2 or call["mode"] != "MAIN" or len(attempts) > 2 or pruned
                or (reason in DECISIONS - {"wins"} and failed)
                or (reason == "challenger-unsimulatable" and failed != {1})):
            raise ValueError("invalid first-pair evidence")
    if truncated:
        return "TRUNCATED", None
    if interrupted:
        # The picker discards returned counters on a propagated exception.
        return "INTERRUPTED", None
    if reason == "single-candidate":
        return "NO_COMPARISON", None
    if selected is None:
        return "FALLBACK", None
    if selected not in scores and selected not in failed:
        raise ValueError("selected candidate was never attempted")
    # pruneBehind requires at least two complete rounds and a surviving leader.
    # The leader may itself fail or be eliminated in a later round.
    pruned = set(pruned)
    for i in pruned:
        if (i in failed or scores[i] < 2
                or not any(n > scores[i] or (n == scores[i] and j not in pruned)
                           for j, n in scores.items())):
            raise ValueError("pruned line lacks a scored comparison")
    if reason == "wins":
        if attempts[-1]["candidate"] != selected or not attempts[-1]["scored"]:
            raise ValueError("win disagrees with final attempt")
        return "IMMEDIATE_WIN", None
    if not scores[selected]:
        return "UNSCORED_SELECTION", 0
    # No line re-enters after failing or being pruned. Scores therefore start in round zero.
    live = {i: n for i, n in scores.items() if i not in failed and i not in pruned}
    opponent = live.get(0, 0) if selected else max((n for i, n in live.items() if i), default=0)
    pairs = min(live.get(selected, 0), opponent)
    if pairs:
        return "PAIRED", pairs
    if selected in live:
        # Eliminating a competitor after comparing scores differs from failing to score it.
        opponents = pruned & {0} if selected else pruned
        opponent = max((scores[i] for i in opponents), default=0)
        if opponent:
            return "PRUNED_PAIR", min(live[selected], opponent)
    return "NO_LIVE_PAIR", 0


def summarize(calls):
    counts = Counter()
    modes = defaultdict(Counter)
    for call in calls:
        counts[call["comparison"]] += 1
        modes[call["mode"]][call["comparison"]] += 1
    return {"counts": dict(counts), "byMode": {mode: dict(rows) for mode, rows in modes.items()}}
