import unittest

from outside import outside


def snapshot(turn):
    return dict(kind="TURN_BEGAN", turn=turn, seat=1 if turn == 31 else 2, elapsedNanos=turn * 1000,
                priorWriteNanos=turn * 7, activity=[
                    dict(seat=s, priorityCalls=turn * s, search=dict(started=3, returned=3, rollouts=5),
                         pickerCalls=[], availability=dict(prioritySkips={"EMPTY": s}, attackSkips={}, returns=[]))
                    for s in range(1, 5)])


class OutsideTests(unittest.TestCase):
    def test_opener_owns_interval_and_following_row_drains_work(self):
        a, b = snapshot(31), snapshot(32)
        a["activity"][0]["pickerCalls"] = [{"prior": True}]
        b["activity"].reverse()
        result = outside(a, b)
        self.assertEqual((result["turn"], result["activeSeat"]), (31, 1))
        self.assertEqual(result["priorityCallsBySeat"], [1, 2, 3, 4])
        self.assertEqual(result["elapsedNanos"] - result["progressWriteNanos"], 993)

    def test_already_running_and_completed_between_snapshots_are_excluded(self):
        a, b = snapshot(31), snapshot(32)
        for row in (a, b):
            row["activity"][0]["search"]["started"] += 1
        self.assertIsNone(outside(a, b))
        b["activity"][0]["search"]["returned"] += 1
        self.assertIsNone(outside(snapshot(31), b))

    def test_skip_counts_must_cover_all_priority_calls_and_turns_must_be_consecutive(self):
        b = snapshot(32)
        b["activity"][1]["availability"]["prioritySkips"].clear()
        with self.assertRaisesRegex(ValueError, "unaccounted priority"):
            outside(snapshot(31), b)
        with self.assertRaisesRegex(ValueError, "consecutive"):
            outside(snapshot(31), snapshot(33))
