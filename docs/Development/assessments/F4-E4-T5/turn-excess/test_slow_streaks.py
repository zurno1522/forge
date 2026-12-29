import unittest

from slow_streaks import HERE, first_pause, load_json, report


def outcome(reason, turn=1, ms=1500, mode="MAIN"):
    return dict(turn=turn, reason=reason, mode=mode, limitNanos=ms * 1_000_000, balance=ms * 1_000_000)


class SlowStreakTest(unittest.TestCase):
    def test_good_return_resets_both_counts_but_changing_turn_does_not(self):
        slow = outcome("too-slow")
        calls = [slow] * 3 + [outcome("kept-heuristic"), slow, outcome("no-time", 2, 100),
                              outcome("too-slow", 3), outcome("too-slow", 4)] + [slow] * 4
        result = first_pause(calls, 750)
        self.assertEqual([c["call"] for c in result["trigger"]], [5, 6, 7, 8])
        self.assertEqual(result["maxFull"], 3)

    def test_end_step_extension_and_equality_at_the_balance(self):
        full = outcome("too-slow", ms=3000, mode="END_STEP")
        short = outcome("too-slow", ms=1500, mode="END_STEP")
        result = first_pause([full, short, full, short], 750)
        self.assertEqual([c["clipped"] for c in result["trigger"]], [False, True, False, True])
        self.assertEqual(result["maxFull"], 2)
        with self.assertRaisesRegex(ValueError, "grant"):
            first_pause([dict(short, balance=3_000_000_000)], 750)

    def test_reconcile_first_pause_and_return_to_search_with_observed_windows(self):
        games = report(load_json(HERE / "streak-calls.json"))
        self.assertEqual([(g["baseMs"], g["turnMs"], g["trigger"][-1]["call"], g["maxFull"],
                           g["nextTurn"], g["pauseSkips"]) for g in games if g["trigger"]],
                         [(750, 3000, 22, 2, 39, 8), (1500, 4000, 29, 2, 59, 15)])
