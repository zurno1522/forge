"""ST73b. Attribute original thread waits in existing marked no-picker turns."""
from collections import Counter
import hashlib
import json
from pathlib import Path
import subprocess
import sys
import tempfile

from outside import HERE, outside, summarize, load_json

PROFILE = HERE.parents[1] / "F4-E4-T5/advance-profile"
sys.path.insert(0, str(PROFILE))
from live import read, turn_windows

PHASE = "forge.game.phase.PhaseHandler."
PRIORITY = "forge.ai.PlayerControllerAi.chooseSpellAbilityToPlayWithContext"
ACTIONS = {
    PRIORITY: "priority",
    "forge.ai.PlayerControllerAi.playChosenSpellAbility": "play",
    "forge.game.zone.MagicStack.resolveStack": "stack",
    PHASE + "declareAttackersTurnBasedAction": "attack",
    PHASE + "declareBlockersTurnBasedAction": "block",
    PHASE + "checkStateBasedEffects": "state",
    "forge.game.GameAction.checkStateEffects": "state",
}
EVAL = "forge.ai.AiController.chooseSpellAbilitiesToPlayFromList"
ATTACK = "forge.ai.AiAttackController.declareAttackers"


def main_action(frames):
    if "INCOMPLETE" in frames:
        return "incomplete"
    # Attribute nested state checks to the outer operation on the game thread.
    return next((ACTIONS[f] for f in reversed(frames) if f in ACTIONS), "other")


SORT = "forge.ai.ComputerUtilMana.sortManaAbilities"
SCORE = "forge.game.spellability.SpellAbility.calculateScoreForManaAbility"
UNTAP = "forge.game.card.Card.canUntap"
REPLACE = "forge.game.replacement.ReplacementHandler.getReplacementList"
BONUS = "forge.ai.ComputerUtilCombat.predictPowerBonusOfBlocker"


def priority_path(frames):
    """Count each frame family once, then require the ordered path seen at timeout."""
    if "INCOMPLETE" in frames:
        return Counter(incomplete=1)
    result = Counter(complete=1)
    for label, method in (("sort", SORT), ("score", SCORE), ("untap", UNTAP),
                          ("replacement", REPLACE), ("blockerBonus", BONUS)):
        if method in frames:
            result[label] += 1
    if REPLACE in frames:
        # ReadLive emits leaf first and omits non-Forge frames. Attribute the innermost lookup.
        handler = REPLACE.rsplit(".", 1)[0]
        outer = frames[frames.index(REPLACE) + 1:]
        caller = next((f for f in outer if not f.startswith((handler + ".", handler + "$"))), "unknown")
        result["caller." + caller] += 1
        if REPLACE in outer:
            result["repeatedLookupFrame"] += 1
    path = iter(reversed(frames))
    if all(method in path for method in (SORT, SCORE, UNTAP, REPLACE)):
        result["sortScoreUntapReplacement"] += 1
        outer = iter(reversed(frames))
        if all(method in outer for method in (BONUS, SORT, SCORE, UNTAP, REPLACE)):
            result["fromBlockerBonus"] += 1
    return result


AI = "forge.ai.AiController."
CARD = "forge.game.card.Card."
ENUMERATE = "forge.ai.ComputerUtilAbility.getSpellAbilities"
ALTERNATIVES = "forge.game.GameActionUtil.getAlternativeCosts"
ZONE_CHECK = "forge.game.GameAction.hasStaticAbilityAffectingZone"


def priority_route(frames):
    """One route per complete stack. Follow only the outer priority's direct Forge path."""
    if "INCOMPLETE" in frames or frames.count(PRIORITY) != 1:
        return "unresolved"
    path = frames[:frames.index(PRIORITY)][::-1]
    wrappers = [AI + method for method in ("chooseSpellAbilityToPlayWithContext",
                "chooseSpellAbilityToPlayNative", "chooseSpellAbilityToPlaySession",
                "chooseSpellAbilityToPlayImpl")]
    if path[:4] != wrappers:
        return "unresolved"
    if path[4:5] == [AI + "chooseBestLandToPlay"]:
        return "landChoice"
    if path[4:6] != [AI + "getSpellAbilityToPlay", ENUMERATE]:
        return "otherPriority"
    if path[6:7] != [CARD + "getAllPossibleAbilities"]:
        return "enumeration.other"
    rest = path[7:]
    if rest and rest[0].startswith(CARD + "lambda$getAllPossibleAbilities$"):
        rest = rest[1:]
    if rest[:1] == [ALTERNATIVES]:
        if rest[1:2] == [ZONE_CHECK]:
            return "enumeration.card.alternative.zoneCheck"
        return "enumeration.card.alternative.other"
    if rest and rest[0].startswith("forge.game.spellability.") and rest[0].endswith((".canPlay", ".isPossible")):
        return "enumeration.card.playability"
    return "enumeration.card.other"


def measure(data, turn, thread):
    waits = Counter()
    samples = Counter()
    priority = Counter()
    routes = Counter()
    evaluation = Counter()
    linked = {}
    previous = turn.start
    for event in sorted(data["forge.EvaluationWait"]):
        if event.thread != thread or event.end <= turn.start or event.begin >= turn.end:
            continue
        if not turn.start < event.begin <= event.end < turn.end or event.begin < previous:
            raise ValueError("overlapping or unbounded game-thread wait")
        previous = event.end
        ident, copied, returned = event.fields[:3]
        pool = ident == "-1"
        role = "attack" if pool else "evaluation"
        frame = ATTACK if pool else EVAL
        starts = [s for s in data["jdk.ThreadStart"] if turn.start < s.begin < event.end
                  and s.fields[0] == str(thread) and frame in s.fields
                  and (event.begin < s.begin if pool else str(s.thread) == ident)]
        if copied != "false" or returned != "true" or not starts or (not pool and len(starts) != 1):
            waits["unmatched"] += 1
            waits["unmatchedNanos"] += event.end - event.begin
            continue
        waits[role] += 1
        waits[role + "Nanos"] += event.end - event.begin
        for launch in starts:
            if launch.thread in linked:
                raise ValueError("duplicate worker association")
            linked[launch.thread] = (max(launch.begin, event.begin), event.end, role)
    for sample in data["jdk.ExecutionSample"]:
        if not turn.start < sample.begin < turn.end:
            continue
        if sample.thread == thread:
            action = main_action(sample.fields)
            samples["main." + action] += 1
            if action == "priority":
                priority.update(priority_path(sample.fields))
                routes[priority_route(sample.fields)] += 1
        elif sample.thread in linked and linked[sample.thread][0] < sample.begin < linked[sample.thread][1]:
            role = linked[sample.thread][2]
            samples["worker." + role] += 1
            if role == "evaluation":
                evaluation.update(priority_path(sample.fields))
        else:
            samples["otherThread"] += 1
    inner = turn.end - turn.start
    return dict(routes=dict(routes), priority=dict(priority), evaluation=dict(evaluation),
                interiorNanos=inner, waits=dict(waits), samples=dict(samples),
                residualNanos=inner - waits["attackNanos"] - waits["evaluationNanos"])


def audit(root):
    report = summarize(load_json(root / "plan.json"), root / "runs")
    known, = (a for a in load_json(PROFILE / "live-results.json")
              if "jfrSha256" in a and a["planDigest"] == report["planDigest"])
    game, = (g for g in report["games"] if g["id"] == known["slot"])
    progress = game["progress"]
    folder = root / "runs" / known["planDigest"] / known["slot"]
    raw = (folder / "progress.jsonl").read_bytes()
    recording = root / "run.jfr"
    if (game["status"] != "NORMAL" or not progress["finalSearchVerified"] or progress["partialTailBytes"]
            or progress["progressSha256"] != known["progressSha256"]
            or hashlib.sha256(raw).hexdigest() != known["progressSha256"]
            or hashlib.sha256(recording.read_bytes()).hexdigest() != known["jfrSha256"]
            or load_json(folder / "attempt.json")["childSha256"] != known["childSha256"]):
        raise ValueError("profile inputs changed")
    with tempfile.TemporaryDirectory() as tmp:
        path = Path(tmp) / "events.txt"
        with path.open("wb") as output:
            subprocess.run(["java", str(PROFILE / "ReadLive.java"), str(recording)], stdout=output, check=True)
        data = read(path)
    rows = [json.loads(line) for line in raw.splitlines()]
    turns = turn_windows(rows, data["forge.Clock"])
    thread, = {e.thread for e in data["forge.Clock"]}
    results = []
    for turn, a, b in zip(turns, rows[:-1], rows[1:], strict=True):
        interval = outside(a, b)
        if interval is None:
            continue
        metrics = measure(data, turn, thread)
        results.append(dict(turn=turn.number, seat=a["seat"], elapsedNanos=interval["elapsedNanos"],
                            priorityCalls=sum(interval["priorityCallsBySeat"]), **metrics))
    totals = {k: sum(t[k] for t in results)
              for k in ("elapsedNanos", "interiorNanos", "priorityCalls", "residualNanos")}
    for key in ("waits", "samples", "priority", "evaluation", "routes"):
        counts = Counter()
        for t in results:
            counts.update(t[key])
        if key in ("priority", "evaluation"):
            callers = sum(n for method, n in counts.items() if method.startswith("caller."))
            if callers != counts["replacement"]:
                raise ValueError("replacement callers do not reconcile")
        totals[key] = dict(sorted(counts.items()))
    if sum(totals["routes"].values()) != totals["priority"].get("complete", 0):
        raise ValueError("priority routes do not reconcile")
    return dict(slot=known["slot"], turns=len(turns), noPicker=len(results),
                progressSha256=known["progressSha256"], jfrSha256=known["jfrSha256"], totals=totals,
                longest=max(results, key=lambda t: t["elapsedNanos"]))


if __name__ == "__main__":
    print(json.dumps([audit(Path(root)) for root in sys.argv[1:]], indent=2, sort_keys=True))
