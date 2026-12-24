import unittest

from operation_timing import summarize


def attempt(*events):
    checks = [dict(site=site, offsetNanos=at, workerTimeouts=0) for site, at in events]
    return dict(candidate=0, round=0, nanos=checks[-1]["offsetNanos"],
                work=dict(startOffsetNanos=10, checksTruncated=False, checks=checks))


def search(mode, line, limit=100, balance=150):
    return dict(turn=5, seat=1, mode=mode, disposition=dict(route=mode),
                reason="too-slow", limitNanos=limit, turnClock=dict(remainingNanos=balance),
                evidence=dict(attempts=[line], truncated=False))


class RolloutCallerTest(unittest.TestCase):
    def test_main_lookahead_after_own_combat_uses_an_independent_advance_count(self):
        line = attempt(("PRIORITY", 1), ("AFTER_CHOICE", 2),
                       ("BEFORE_ADVANCE", 3), ("AFTER_ADVANCE", 11),
                       ("BEFORE_SCORE", 12), ("AFTER_SCORE", 15),
                       ("BEFORE_ADVANCE", 17), ("AFTER_ADVANCE", 40),
                       ("PRIORITY", 41), ("AFTER_CHOICE", 55),
                       ("BEFORE_ADVANCE", 60), ("AFTER_ADVANCE", 100))
        report = summarize([search("MAIN", line)])
        groups = report["byCaller"]
        self.assertEqual({key: row["elapsedNanos"] for key, row in groups.items()},
                         dict(mainChoice=1, mainToMain2=8, lookaheadToMain1=23,
                              opponentChoice=14, opponentToMain2=40))
        self.assertEqual(groups["opponentToMain2"]["limitExcessNanos"], 10)
        self.assertEqual(groups["opponentToMain2"]["turnExcessNanos"], 0)

    def test_held_mana_score_before_response_advance_is_not_opponent_lookahead(self):
        line = attempt(("BEFORE_SCORE", 0), ("AFTER_SCORE", 5),
                       ("BEFORE_RESOLVE", 6), ("AFTER_RESOLVE", 10),
                       ("BEFORE_ADVANCE", 12), ("AFTER_ADVANCE", 170))
        groups = summarize([search("RESPOND", line), search("MAIN", line)])["byCaller"]
        self.assertEqual(set(groups), {"responseToEnd", "lookaheadToMain1"})
        self.assertEqual(groups["responseToEnd"]["turnExcessNanos"], 30)
        self.assertEqual(groups["responseToEnd"]["limitExcessNanos"], 80)

    def test_end_step_turn_transition_is_distinct_from_combat_and_unknown_paths(self):
        line = attempt(("BEFORE_ADVANCE", 2), ("AFTER_ADVANCE", 5),
                       ("PRIORITY", 8), ("AFTER_CHOICE", 11),
                       ("BEFORE_ADVANCE", 12), ("AFTER_ADVANCE", 16))
        groups = summarize([search("END_STEP", line), search("BLOCKED", line)])["byCaller"]
        self.assertEqual(groups["endStepToMain1"]["elapsedNanos"], 3)
        self.assertEqual(groups["nextTurnToMain2"]["elapsedNanos"], 4)
        self.assertEqual(groups["combatToMain2"]["elapsedNanos"], 3)
        self.assertEqual(groups["unknownAdvance"]["elapsedNanos"], 4)
        self.assertEqual(groups["combatChoice"]["durationNanos"]["observed"], 1)
        self.assertEqual(groups["nextTurnChoice"]["durationNanos"]["observed"], 1)
