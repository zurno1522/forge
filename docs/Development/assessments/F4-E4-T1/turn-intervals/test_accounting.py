import unittest
from dataclasses import replace

from accounting import Boundary, Turn, account


class TurnAccounting(unittest.TestCase):
    owner = Turn("original", 9, 1)
    calls = [0, 1, 0, 0]

    def setUp(self):
        edges = [(20, "start"), (23, "phase", "MAIN1"), (25, "enter", "priority", 2),
                 (27, "enter", "land", 2), (30, "exit", "land", 2), (31, "exit", "priority", 2),
                 (31, "enter", "play", 2), (34, "exit", "play", 2), (35, "phase", "CLEANUP"),
                 (37, "phase", "CLEANUP"), (40, "end")]
        self.events = [Boundary(self.owner, i, *edge) for i, edge in enumerate(edges)]

    def test_skip_combat_repeat_cleanup_and_include_land_only_once(self):
        result = account(self.owner, 20, 40, self.calls, self.events)
        self.assertEqual(result["phases"], [["transition", 3], ["MAIN1", 12], ["CLEANUP", 2], ["CLEANUP", 3]])
        self.assertEqual(result["activity"], {"priority": 6, "play": 3, "residual": 11})
        self.assertEqual(result["landWithinPriority"], 3)
        self.assertEqual(result["priorityNanosBySeat"], [0, 6, 0, 0])

    def test_combat_boundaries_allow_a_zero_duration_phase(self):
        edges = [(20, "start"), (20, "phase", "COMBAT_BEGIN"), (20, "phase", "COMBAT_DECLARE_ATTACKERS"),
                 (20, "enter", "attack"), (40, "exit", "attack"), (40, "end")]
        events = [Boundary(self.owner, i, *edge) for i, edge in enumerate(edges)]
        result = account(self.owner, 20, 40, [0] * 4, events)
        self.assertEqual(result["activity"]["attack"], 20)
        self.assertEqual(result["phases"][1], ["COMBAT_BEGIN", 0])
        events[2] = replace(events[2], name="COMBAT_DECLARE_BLOCKERS")
        with self.assertRaisesRegex(ValueError, "wrong phase"):
            account(self.owner, 20, 40, [0] * 4, events)

    def test_missing_interrupted_or_foreign_work_cannot_become_residual_time(self):
        for i, changes in [(1, dict(ordinal=3)), (2, dict(nanos=22)), (3, dict(seat=3)),
                           (4, dict(kind="interrupt")), (5, dict(name="play")),
                           (6, dict(owner=Turn("copy", 9, 1))), (7, dict(owner=Turn("original", 9, 2))),
                           (10, dict(nanos=39))]:
            events = self.events.copy()
            events[i] = replace(events[i], **changes)
            with self.subTest(i=i), self.assertRaises(ValueError):
                account(self.owner, 20, 40, self.calls, events)
        with self.assertRaisesRegex(ValueError, "missing close"):
            account(self.owner, 20, 40, self.calls, self.events[:-1])
        with self.assertRaisesRegex(ValueError, "priority mismatch"):
            account(self.owner, 20, 40, [1, 0, 0, 0], self.events)

    def test_missing_phase_stream_cannot_report_an_entire_turn_as_transition(self):
        with self.assertRaisesRegex(ValueError, "no observed phase"):
            account(self.owner, 20, 40, [0] * 4, [self.events[0], replace(self.events[-1], ordinal=1)])
