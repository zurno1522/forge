import tempfile
import unittest
from pathlib import Path

import combat_timing


class CombatTimingTest(unittest.TestCase):
    def test_expiry_is_separate_even_when_the_coordinator_received_a_result(self):
        with tempfile.TemporaryDirectory() as temp:
            path = Path(temp) / "child.log"
            path.write_bytes(b"unrelated message\n"
                             b"COMBAT_WORKER_V1 MAIN 13 RETURNED EXPIRED 75 1 0 1 60\n"
                             b"COMBAT_WORKER_V1 MAIN 13 TIMED_OUT RETURNED 88 0 0 0 0\n"
                             b"COMBAT_WORKER_V1 MAIN 13 RETURNED RETURNED 87 0 0 0 0\n"
                             b"COMBAT_WORKER_V1 COPY 22 RETURNED RETURNED 100000000 3 1 0 90000000\r\n"
                             b"COMBAT_WORKER_V1 COPY 22 RETURNED RETURNED 102")
            report = combat_timing.summarize(path)
        self.assertTrue(report["partialTail"])
        self.assertEqual(report["observed"], 4)
        groups = report["groups"]
        self.assertEqual(groups["MAIN/interrupted"]["workers"], 2)
        self.assertEqual(groups["MAIN/interrupted"]["aborted"], 1)
        self.assertEqual(groups["MAIN/interrupted"]["predictionNanos"], 60)
        self.assertIsNone(groups["MAIN/ordinary"]["longestPredictionTotal"])
        self.assertEqual(groups["COPY/slow"]["noAttackers"], 1)
        self.assertEqual(groups["COPY/slow"]["longestPredictionTotal"]["turn"], 22)

    def test_rejects_impossible_durations_and_double_counting(self):
        for counts in (b"10 1 0 0 11", b"10 2 2 1 5", b"10 0 0 0 1", b"10 1 0 0 -1"):
            with self.subTest(counts=counts), self.assertRaises(ValueError):
                combat_timing.parse(b"COMBAT_WORKER_V1 COPY 2 RETURNED RETURNED " + counts)
