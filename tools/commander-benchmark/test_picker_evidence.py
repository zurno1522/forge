import unittest

from picker_cost import interval, measure
from rollout_stages import STAGES


def sample(round_index, candidate, scored=True, nanos=10):
    return dict(round=round_index, candidate=candidate, scored=scored, nanos=nanos)


def search(attempts, selected=0, reason="kept-heuristic", pruned=()):
    nanos = dict.fromkeys(STAGES, 0)
    nanos["COPY"] = 10
    stages = dict(nanos=nanos, startOffsetNanos=2, transitions=1, checks=0, lastCheckSite=None,
                  lastCheckNanos=None, previousGapNanos=None, lateByNanos=None, interruptedStage=None)
    evidence = dict(candidates=3, playCap=6, selected=selected, attempts=attempts,
                    pruned=list(pruned), truncated=False)
    return dict(mode="MAIN", firstNanos=10, firstStatus="SCORED", requestedNanos=50,
                budgetNanos=50, limitNanos=100, buildNanos=2, checkNanos=12,
                gate="ALLOWED", rollouts=len(attempts), decided=selected is not None,
                reason=reason, stages=stages, evidence=evidence)


def read(call):
    return measure(call, staged=True, evidence=True)


class PickerEvidenceTest(unittest.TestCase):
    def test_two_attempts_can_mean_one_usable_line(self):
        calls = [sample(0, 0), sample(0, 1, False)]
        kept = read(search(calls))
        self.assertEqual((kept["comparison"], kept["pairedRounds"]), ("NO_LIVE_PAIR", 0))
        self.assertEqual(read(search(calls, 1, "override"))["comparison"], "UNSCORED_SELECTION")
        calls.append(sample(0, 2))
        other = read(search(calls, 2, "target-override"))
        self.assertEqual((other["comparison"], other["pairedRounds"]), ("PAIRED", 1))

    def test_counts_common_rounds_and_excludes_later_failures(self):
        calls = [sample(r, c) for r in range(3) for c in range(2)]
        calls.append(sample(3, 0))
        self.assertEqual(read(search(calls, 1, "override"))["pairedRounds"], 3)
        calls.append(sample(3, 1, False))
        self.assertEqual(read(search(calls))["comparison"], "NO_LIVE_PAIR")

    def test_pruning_after_scoring_is_distinct_from_a_failed_challenger(self):
        calls = [sample(r, c) for r in range(2) for c in range(2)]
        for picked, reason in ((0, "hold"), (1, "target-override")):
            result = read(search(calls, picked, reason, pruned=[1 - picked]))
            self.assertEqual((result["comparison"], result["pairedRounds"]), ("PRUNED_PAIR", 2))
        three = [sample(r, c) for r in range(2) for c in range(3)]
        self.assertEqual(read(search(three, pruned=[2]))["comparison"], "PAIRED")
        self.assertEqual(read(search(three, 2, "override", pruned=[2]))["comparison"], "NO_LIVE_PAIR")
        for invalid in (search(calls, 2, "override"), search(calls[:2], pruned=[1]),
                        search(calls, pruned=[0, 1]), search(calls, pruned=[2]),
                        search([sample(0, 0), sample(0, 1, False), sample(1, 0)])):
            with self.subTest(call=invalid), self.assertRaises(ValueError):
                read(invalid)

    def test_no_preference_from_a_win_shortcut_or_interrupted_search(self):
        win = search([sample(0, 0)], reason="wins")
        win.update(gate="NOT_REACHED", checkNanos=None)
        self.assertEqual(read(win)["comparison"], "IMMEDIATE_WIN")
        interrupted = search([sample(0, 0), sample(0, 1)], None, "deadline")
        interrupted["rollouts"] = 0  # Propagated expiry discards the picker's result counters.
        self.assertEqual(read(interrupted)["comparison"], "INTERRUPTED")
        truncated = search([sample(r, c) for r in range(128) for c in range(2)])
        truncated["evidence"]["truncated"] = True
        truncated["rollouts"] += 1
        self.assertEqual(read(truncated)["comparison"], "TRUNCATED")

    def test_rejects_bad_indices_missing_attempts_and_impossible_clocks(self):
        for attempts in ([sample(0, 0)] + [a] for a in
                         (sample(0, 0), sample(0, 2), sample(1, 1), sample(0, True))):
            with self.subTest(attempts=attempts), self.assertRaises(ValueError):
                read(search(attempts))
        call = search([sample(0, 0), sample(0, 1)])
        with self.assertRaises(ValueError):
            read(dict(call, rollouts=3))
        with self.assertRaises(ValueError):
            measure(call, staged=True)  # V3 cannot silently accept new fields.
        row = dict(seat=1, pickerCalls=[call])
        totals = dict(returned=1, rollouts=2, decidedByRollouts=1, **{"reason:kept-heuristic": 1})
        with self.assertRaisesRegex(ValueError, "turn interval"):
            interval(row, {}, totals, 4, 21, staged=True, evidence=True)
        self.assertEqual(interval(row, {}, totals, 4, 22, staged=True, evidence=True)[0]["turn"], 4)
