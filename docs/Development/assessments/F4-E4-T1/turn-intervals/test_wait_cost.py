from hashlib import sha256
from pathlib import Path
import unittest

from wait_cost import partition, priority_calls, review, read_closed

EXAMPLES = Path(__file__).parent / "waits/examples"


class WorkerAccounting(unittest.TestCase):
    def test_native_turns_with_and_without_search_reconcile_get_and_activity(self):
        for name, started in (("single", 25), ("mixed", 23)):
            with self.subTest(name=name):
                result = review(EXAMPLES / name)
                self.assertEqual(result["evaluationsPerCall"], {0: 83 - started, 1: started})
                self.assertEqual(result["getOutcomes"], {"RETURNED": started})
                self.assertEqual(sum(result["controllerNanos"].values()), result["priorityNanos"])
                self.assertGreater(result["getNanos"]["during"], 0)
                self.assertLessEqual(result["getNanos"]["during"], result["workerNanos"])
                self.assertLessEqual(result["getNanos"]["during"], result["controllerNanos"]["wait"])

    def test_interrupted_native_call_has_two_workers_and_separate_cleanup(self):
        path = EXAMPLES / "repeated"
        edges = (path / "edges.txt").read_bytes()
        rows = read_closed(path / "waits.txt")
        result = partition(edges, rows, 192428820 - 3143727)
        self.assertEqual(result["evaluationsPerCall"], {2: 1})
        self.assertEqual(result["getOutcomes"], {"RETURNED": 1, "INTERRUPTED": 1})
        self.assertEqual(result["workerOutcomes"], {"returned": 2})
        self.assertEqual(result["controllerNanos"]["cancel"], 191742963 - 190843541)
        self.assertEqual(result["controllerNanos"]["wait"], 132356918 - 98547741 + 186714770 - 171183810)
        self.assertLess(result["getNanos"]["during"], result["workerNanos"])

    def setUp(self):
        self.edges = b"CAPTURE 1 7 2 0 0\n1 0 2 enter priority 3\n1 1 102 exit priority 3\n"
        self.header = "WAITS " + sha256(self.edges).hexdigest()
        self.rows = [self.header + " 1 2", "P 1 0 3 2",
                     "E 8 4 5 10 30 RETURNED -1 -1 false 6 27 2",
                     "E 9 32 35 40 50 TIMED_OUT 57 77 false 48 65 1"]

    def test_worker_can_run_before_wait_and_through_cancellation(self):
        result = partition(self.edges, self.rows, 100)
        self.assertEqual(result["controllerNanos"], dict(prepare=4, launch=10, wait=30, cancel=20, other=36))
        self.assertEqual(result["workerNanos"], 38)
        self.assertEqual(result["getNanos"], dict(before=8, during=19, after=3, neverEntered=0))
        self.assertEqual(result["workerOutcomes"], {"expired": 1, "returned": 1})

    def test_cancellation_before_worker_entry_and_exceptional_completion(self):
        self.rows[2] = "E 8 4 5 10 25 ERROR 27 30 false 6 23 3"
        self.rows[3] = "E 9 32 35 40 50 TIMED_OUT 57 77 false -1 -1 0"
        result = partition(self.edges, self.rows, 100)
        self.assertEqual(result["workerNanos"], 17)
        self.assertEqual(result["getNanos"], dict(before=0, during=13, after=2, neverEntered=10))
        self.assertEqual(result["workerOutcomes"], {"threw": 1, "notStarted": 1})

    def test_foreign_binding_or_missing_zero_worker_call_rejected(self):
        with self.assertRaisesRegex(ValueError, "unbound"):
            partition(self.edges.replace(b"1 0 2", b"1 0 3"), self.rows, 99)
        with self.assertRaisesRegex(ValueError, "missing priority"):
            partition(self.edges, [self.header + " 0 0"], 100)

    def test_impossible_ownership_and_clocks(self):
        for index, field, value in [(1, 1, 2), (1, 2, 1), (1, 3, 2), (2, 1, 7), (3, 1, 8),
                                    (3, 2, 29), (3, 7, 49), (3, 8, 103), (3, 11, 78),
                                    (2, 10, 4), (2, 11, 31), (2, 12, 3)]:
            rows = self.rows.copy()
            parts = rows[index].split()
            parts[field] = str(value)
            rows[index] = " ".join(parts)
            with self.subTest(row=rows[index]), self.assertRaises(ValueError):
                partition(self.edges, rows, 100)

    def test_worker_finished_before_get_or_started_only_after_timeout(self):
        self.rows[2] = "E 8 4 5 10 30 RETURNED -1 -1 false 6 9 1"
        self.rows[3] = "E 9 32 35 40 50 TIMED_OUT 57 77 false 52 61 1"
        result = partition(self.edges, self.rows, 100)
        self.assertEqual(result["getNanos"], dict(before=10, during=0, after=20, neverEntered=0))
        self.assertEqual(result["workerNanos"], 12)

    def test_two_evaluations_keep_retry_gap_and_cancellation_handling_separate(self):
        call, = priority_calls(self.edges, self.rows)
        self.assertEqual(call["otherNanos"], dict(before=2, between=2, beforeCancel=7, after=25))
        self.assertEqual(sum(call["otherNanos"].values()), call["controllerNanos"]["other"])

    def test_land_removed_from_evaluation_free_calls_and_from_evaluation_gaps(self):
        edges = (b"CAPTURE 1 7 10 0 0\n"
                 b"1 0 2 enter priority 3\n1 1 5 enter land 3\n1 2 9 exit land 3\n1 3 10 exit priority 3\n"
                 b"1 4 11 enter priority 2\n1 5 14 enter land 2\n1 6 18 exit land 2\n"
                 b"1 7 48 enter land 2\n1 8 50 exit land 2\n1 9 53 exit priority 2\n")
        rows = ["WAITS " + sha256(edges).hexdigest() + " 2 1", "P 1 0 3 0", "P 1 4 2 1",
                "E 8 20 21 24 42 RETURNED -1 -1 false 22 40 1"]
        idle, active = priority_calls(edges, rows)
        self.assertEqual(idle["otherNanos"], dict(noEvaluation=4, land=4, beforeCancel=0))
        self.assertEqual(active["otherNanos"], dict(before=5, land=6, after=9, beforeCancel=0))
        rows[-1] = rows[-1].replace("8 20", "8 17")
        with self.assertRaisesRegex(ValueError, "land overlaps"):
            priority_calls(edges, rows)
