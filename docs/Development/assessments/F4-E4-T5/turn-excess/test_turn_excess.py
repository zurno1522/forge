import unittest
from turn_excess import attribute


def call(left, duration, limit, stop=None, turn=1):
    return dict(seat=4, turn=turn, limitNanos=limit,
                turnClock=dict(turnBudgetNanos=2000, remainingNanos=left,
                               elapsedNanos=duration, chargedNanos=duration),
                disposition=dict(route="MAIN"), comparison="FALLBACK", stops=[stop] if stop else [])


class ExcessTest(unittest.TestCase):
    def test_picker_overrun_reduces_next_allowance_without_itself_exceeding_turn(self):
        calls = [call(2000, 930, 900, "AFTER_CHOICE"), call(1070, 1090, 1070, "AFTER_ADVANCE"),
                 call(2000, 40, 900, turn=2)]
        intervals = [dict(call=1, seat=4, turn=1, route="MAIN", startNanos=700, endNanos=925,
                          limitNanos=900, previousSite="PRIORITY", stopSite="AFTER_CHOICE"),
                     dict(call=2, seat=4, turn=1, route="MAIN", startNanos=1010, endNanos=1080,
                          limitNanos=1070, previousSite="BEFORE_ADVANCE", stopSite="AFTER_ADVANCE")]
        result = attribute(calls, intervals)
        self.assertEqual(result["later"], [dict(call=2, turn=1, balance=1070,
                                                priorExcess=30, priorWithinGrant=900, comparison="FALLBACK")])
        self.assertEqual(result["excessNanos"]["picker"],
                         {"AFTER_CHOICE": 25, "AFTER_ADVANCE": 10, "afterCheck": 15})
        self.assertEqual(result["excessNanos"]["turn"], {"AFTER_ADVANCE": 10, "afterCheck": 10})

    def test_unmarked_late_return_is_never_assigned_to_phase_advancement(self):
        result = attribute([call(2000, 908, 900)], [])
        self.assertEqual(result["excessNanos"]["picker"], {"outsideRecordedCrossing": 8})
        with self.assertRaisesRegex(ValueError, "missing crossing"):
            attribute([call(2000, 908, 900, "AFTER_ADVANCE")], [])
        with self.assertRaisesRegex(ValueError, "seat-turn"):
            attribute([call(2000, 908, 900), call(1100, 80, 900)], [])
