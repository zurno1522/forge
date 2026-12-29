import unittest

from turn_consistency import agreement, changes, report


class TurnConsistencyTest(unittest.TestCase):
    def test_fallback_is_neither_a_baseline_choice_nor_a_replacement_partner(self):
        result = agreement([0, None, None, 0, 1, 1, 1, 0])
        self.assertEqual(result, dict(searches=8, scored=6, overrides=3, eligible=2, agree=1, bothOverride=1))

    def test_recorded_switches_reconcile_with_changed_depth_and_retained_stream(self):
        rows = report()
        delta = next(r for r in rows if r["hits"] == 6 and r["priorMs"] == 3500 and r["turnMs"] == 5000)
        self.assertEqual(delta["vsPreviousSecond"]["neither"], 1)
        self.assertEqual(delta["vsPreviousSecond"]["matched"], 15)
        self.assertEqual(delta["differences"], [dict(run=5, stream=0, before=1, after=0,
                                                    roundsBefore=5, roundsAfter=6)])

    def test_lost_and_new_comparisons_are_not_recommendation_changes(self):
        low = [None, 0, 1, 1, 0, 0, None, None]
        high = [0, None, 0, 1, 1, 1, None, 1]
        self.assertEqual(changes(low, high), dict(matched=4, toOverride=2, toBaseline=1,
                                                  gained=2, lost=1, neither=1))
        with self.assertRaises(ValueError):
            changes(low, high[:-1])
