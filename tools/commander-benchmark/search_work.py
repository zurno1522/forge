"""Measure work done in explicit simulated follow-up loops. No raw game objects or scores."""
from collections import Counter, defaultdict

import operation_timing
from resource_report import distribution

FIELDS = {"startOffsetNanos", "loops", "choices", "passes", "submissions"}
MAX_LOOPS = {"MAIN": 4, "RESPOND": 1, "END_STEP": 2, "BLOCKED": 1, "ATTACK": 1}


STOP_SITES = {"BEFORE_REVALIDATE", "AFTER_REVALIDATE", "AFTER_TARGET", "BEFORE_COPY", "AFTER_COPY",
              "AFTER_SHUFFLE", "BEFORE_APPLY", "AFTER_APPLY", "BEFORE_RESOLVE", "AFTER_RESOLVE",
              "BEFORE_ADVANCE", "AFTER_ADVANCE", "PRIORITY", "AFTER_CHOICE", "AFTER_PLAY",
              "BEFORE_SCORE", "AFTER_SCORE", "CLEANUP"}


def check_stop(call, attempt, index, end):
    site = attempt["work"]["stopSite"]
    cutoff = call.get("firstLimitNanos", call["limitNanos"]) if index == 0 else call["limitNanos"]
    if (site is not None) != (end > cutoff):
        raise ValueError("stop site disagrees with elapsed attempt")
    if site is not None:
        attempts = call["evidence"]["attempts"]
        if (not isinstance(site, str) or site not in STOP_SITES or attempt["scored"] or index != len(attempts) - 1
                or call["evidence"]["truncated"] or (index == 1 and call["decided"])):
            raise ValueError("invalid stopped attempt")
        work = attempt["work"]
        if ((site == "AFTER_CHOICE" and not work["choices"])
                or (site == "AFTER_PLAY" and not work["submissions"])
                or (site == "PRIORITY" and not work["loops"])):
            raise ValueError("stop site disagrees with follow-up work")
    if index == 0:
        status = call["firstStatus"]
        if ((site is not None) != (call["gate"] == "BOUNDARY")
                or (site == "PRIORITY") != (status == "ROLLOUT_LIMIT")
                or (status == "BOUNDARY_LIMIT" and site is None)):
            raise ValueError("first stop disagrees with picker gate")


STOP_REASONS = {"interruptedWaits": "COPIED_WAIT_INTERRUPTED", "workerErrors": "COPIED_WORKER_ERROR",
                "workerTimeouts": "COPIED_WORKER_TIMEOUT", "workerExpiries": "COPIED_WORKER_EXPIRED",
                "priorityExpiries": "COPIED_PRIORITY_EXPIRED"}
WAIT_FIELDS = {"elapsedNanos", "workerTimeouts"}
SIGNAL_FIELDS = {"elapsedNanos", *STOP_REASONS}


def validate(call, *, guarded=False, operations=False, research=False):
    evidence = call["evidence"]
    fields = FIELDS | {"stopSite"} if guarded else FIELDS
    if operations:
        fields |= {"checks", "checksTruncated"}
    if research:
        fields = fields | {"copiedChoices"}
    previous_end = 0
    for i, attempt in enumerate(evidence["attempts"]):
        data = attempt["work"]
        expected = fields
        if research and isinstance(data, dict) and "failure" in data:
            expected = fields | {"failure"}
        if (not isinstance(data, dict) or data.keys() != expected
                or any(type(data[key]) is not int or not 0 <= data[key] < 2**63 for key in FIELDS)):
            raise ValueError("invalid follow-up work")
        offset, loops, choices = data["startOffsetNanos"], data["loops"], data["choices"]
        if research:
            samples = data["copiedChoices"]
            if (not isinstance(samples, list) or len(samples) != choices
                    or any(not isinstance(s, dict) or s.keys() not in (WAIT_FIELDS, SIGNAL_FIELDS)
                           or any(type(n) is not int or not 0 <= n < 2**63 for n in s.values()) for s in samples)
                    or sum(s["elapsedNanos"] for s in samples) > attempt["nanos"]):
                raise ValueError("copied timing disagrees with attempt")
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
        if guarded:
            check_stop(call, attempt, i, previous_end)
        if operations:
            operation_timing.validate(call, attempt, i, STOP_SITES)


PRE_APPLICATION = {"REVALIDATION_FAILED", "TARGET_FAILED"}
APPLICATION = {"ABILITY_NOT_FOUND", "LAND_INELIGIBLE", "COPIED_TARGETS", "PAYMENT_FAILED", "PLAY_REJECTED"}
LOOKUP_FAILURES = {"COPIED_MODES", "FLASHBACK_COST_MISMATCH"}
OTHER_FAILURES = {"NO_COMBAT", "ATTACK_MAP", "ADVANCE", "ERROR", "NO_SCORE"}


def check_research_attempts(call, version):
    """V13 allowed scored waits. V14 rejects waits. V15 also rejects expiry, errors and interruption."""
    detailed = version in ("COMMANDER_PROGRESS_V15", "COMMANDER_PROGRESS_V16", "COMMANDER_PROGRESS_V17")
    fields = SIGNAL_FIELDS if detailed else WAIT_FIELDS
    before_play = PRE_APPLICATION | APPLICATION
    if detailed:
        before_play |= LOOKUP_FAILURES
    allowed = before_play | OTHER_FAILURES | set(STOP_REASONS.values())
    for index, attempt in enumerate(call["evidence"]["attempts"]):
        work = attempt["work"]
        samples = work["copiedChoices"]
        if any(s.keys() != fields for s in samples):
            raise ValueError("copied timing fields disagree with version")
        if version == "COMMANDER_PROGRESS_V13" or attempt["scored"]:
            if "failure" in work:
                raise ValueError("unexpected research failure")
            if version == "COMMANDER_PROGRESS_V13":
                continue
        # Same precedence as RolloutGuard if more than one signal occurs in a single choice.
        stops = [(i, reason) for i, sample in enumerate(samples)
                 for key, reason in STOP_REASONS.items() if sample.get(key)]
        if stops and (attempt["scored"] or stops[0][0] != len(samples) - 1
                      or work["choices"] != work["passes"] + work["submissions"] + 1):
            raise ValueError("copied failure contributed a choice or score")
        if attempt["scored"]:
            continue
        reason = work.get("failure")
        if (not isinstance(reason, str) or reason not in allowed
                or (reason in STOP_REASONS.values() and not stops)
                or (stops and reason not in {stops[0][1], "ERROR"})
                or (reason in before_play and work["loops"])
                or (reason in {"NO_COMBAT", "ATTACK_MAP"} and call["mode"] != "ATTACK")
                or (reason == "ADVANCE" and call["mode"] != "END_STEP")):
            raise ValueError("invalid research failure")
        if not index:
            expected = reason if reason in PRE_APPLICATION | {"ERROR"} else "NO_SCORE"
            if call["firstStatus"] != expected:
                raise ValueError("research failure contradicts first status")
        # An immediate win returns before the picker checks the heuristic line.
        if attempt["candidate"] == 0 and call["decided"] and call["reason"] != "wins":
            raise ValueError("rollout recommendation after failed baseline")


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
            if call["limitNanos"] is None:
                continue
            cutoff = call.get("firstLimitNanos", call["limitNanos"]) if key == "baseline" else call["limitNanos"]
            excess = work["startOffsetNanos"] + attempt["nanos"] - cutoff
            if excess > 0:
                past_limit.append(excess)
                late_scored += attempt["scored"]
        result[key] = dict(counts, attempts=len(rows), scored=sum(a["scored"] for _, a in rows),
                           durationNanos=distribution(a["nanos"] for _, a in rows),
                           pastLimitNanos=distribution(past_limit), scoredPastLimit=late_scored,
                           unscoredPastLimit=len(past_limit) - late_scored)
        if "stopSite" in rows[0][1]["work"]:
            result[key]["stopSites"] = dict(Counter(a["work"]["stopSite"] for _, a in rows
                                                    if a["work"]["stopSite"] is not None))
    return result
