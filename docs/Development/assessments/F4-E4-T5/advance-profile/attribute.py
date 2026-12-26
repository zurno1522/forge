"""Attribute only confirmed picker-thread samples inside clock brackets."""
import argparse
from collections import Counter
from pathlib import Path
import sys

from check import RECORDED, matched_intervals, read_calls, read_events

PHASE = "forge.game.phase.PhaseHandler."
PICKER = "forge.ai.simulation.FlatMonteCarloPicker."
ADVANCES = {PHASE + "devAdvanceToPhase", PHASE + "devAdvanceThroughTurnEnd"}
CATEGORIES = {
    PHASE + "declareAttackersTurnBasedAction": "attackers",
    PHASE + "declareBlockersTurnBasedAction": "blockers",
    "forge.game.combat.Combat.assignCombatDamage": "damage",
    "forge.game.combat.Combat.dealAssignedDamage": "damage",
    "forge.game.GameAction.dealDamage": "damage",
    PHASE + "checkStateBasedEffects": "state",
    "forge.game.GameAction.checkStateEffects": "state",
    "forge.game.zone.MagicStack.resolveStack": "resolution",
    "forge.ai.simulation.GameSimulator.resolveStack": "resolution",
}


def category(frames, caller):
    """Walk leaf first, stopping at the advance called by this picker."""
    for root, method in enumerate(frames):
        if method in ADVANCES and root + 1 < len(frames) and frames[root + 1] == PICKER + caller:
            for frame in frames[:root]:
                if frame.startswith("forge.game.trigger.TriggerHandler."):
                    return "trigger"
                if frame in CATEGORIES:
                    return CATEGORIES[frame]
            return "residual"
    raise ValueError("missing advance or wrong rollout caller")


def windows(base, mirror):
    signatures = {}
    if mirror:
        read_calls(Path(__file__).with_name("samples.txt"), signatures=signatures)
    calls, expected = read_calls(base / "samples.txt", mirror, signatures)
    marks, stacks, loss = read_events(base / "events.txt")
    for block in RECORDED:
        matches = matched_intervals(expected[block], marks[block], stacks[block], block in loss)
        modes = [mode for b, _, mode, enabled in calls if b == block and enabled for _ in range(2)]
        for mode, (_, samples) in zip(modes, matches, strict=True):
            yield mode, [(block, time, thread) for time, thread in samples]


def reconcile(groups, lines, extract=False):
    expected = [key for _, samples in groups for key in samples]
    wanted = set(expected)
    if len(wanted) != len(expected):
        raise ValueError("ambiguous sample")
    frames = {}
    for line in lines:
        tag, *fields = line.split()
        if tag != "FRAME":
            if extract and tag in ("MARK", "STACK"):
                continue
            raise ValueError("unexpected frame record")
        key = tuple(map(int, fields[:3]))
        if extract and key not in wanted:
            continue
        if key in frames:
            raise ValueError("duplicate frame record")
        frames[key] = fields[3:]
    if set(frames) != wanted:
        raise ValueError("frame records do not match bracketed samples")
    counts = Counter()
    for mode, samples in groups:
        counts[mode, "sampled" if samples else "unsampled"] += 1
        for key in samples:
            counts[mode, category(frames[key], "rollout" + mode.title())] += 1
    if extract:
        for key in sorted(frames):
            print("FRAME", *key, *frames[key])
    return counts


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("directory", type=Path, nargs="?", default=Path(__file__).parent)
    parser.add_argument("--mirror", action="store_true")
    parser.add_argument("--extract", action="store_true", help="filter fresh Java output from stdin")
    args = parser.parse_args()
    groups = list(windows(args.directory, args.mirror))
    if args.extract:
        reconcile(groups, sys.stdin, True)
    else:
        with (args.directory / "frames.txt").open() as lines:
            for key, count in sorted(reconcile(groups, lines).items()):
                print(*key, count)
