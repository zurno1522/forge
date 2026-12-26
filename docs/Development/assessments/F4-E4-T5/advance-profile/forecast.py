"""ST72a caller inventory on the retained marked games. Samples are not invocation counts."""
from collections import Counter
import json
from pathlib import Path
import sys

from live import read


def origin(frames):
    prefix = "forge.ai.ComputerUtil."
    if "INCOMPLETE" in frames:
        raise ValueError("incomplete prediction stack")
    if prefix + "predictNextCombat" not in frames:
        return None
    # Attribute the outer request once if forecasting invokes another prediction.
    i = len(frames) - frames[::-1].index(prefix + "predictNextCombat")
    while i < len(frames) and frames[i] in (prefix + "predictNextCombatsRemainingLife",
                                           prefix + "predictNextCombatsDanger"):
        i += 1
    if i == len(frames):
        return "unknown"
    caller = frames[i]
    if caller == prefix + "evaluateBoardPositionChanged":
        if "forge.ai.AiAttackController.choosePreferredDefenderPlayer" in frames[i:]:
            return "boardDuringDefenderChoice"
        return "boardOther"
    if caller.startswith(prefix + "lambda$aiLifeInDanger$"):
        return "lifeDanger"
    return {
        "forge.ai.AiAttackController.notNeededAsBlockers": "reserve",
        "forge.ai.simulation.FlatMonteCarloPicker.riskAdjustment": "risk",
        "forge.ai.ability.EffectAi.checkApiLogic": "effect",
    }.get(caller, caller)


def inventory(data):
    clocks = sorted(data["forge.Clock"])
    if clocks[0].fields[0] != "-1" or clocks[-1].fields[0] != "0":
        raise ValueError("missing match boundary")
    workers = {e.thread: e.begin for e in data["jdk.ThreadStart"]
               if "forge.ai.AiController.chooseSpellAbilitiesToPlayFromList" in e.fields}
    counts = Counter()
    for sample in data["jdk.ExecutionSample"]:
        if clocks[0].end < sample.begin < clocks[-1].begin:
            caller = origin(sample.fields)
            if caller:
                counts[caller, sample.thread in workers and workers[sample.thread] < sample.begin] += 1
    return [{"origin": name, "evaluationThreadStart": started, "samples": value}
            for (name, started), value in sorted(counts.items())]


if __name__ == "__main__":
    print(json.dumps(inventory(read(Path(sys.argv[1]))), indent=2))
