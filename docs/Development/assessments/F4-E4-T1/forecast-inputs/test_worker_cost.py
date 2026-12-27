from pathlib import Path
import unittest

from worker_cost import compare


class WorkerCostReview(unittest.TestCase):
    lines = Path(__file__).with_name("worker-cost.txt").read_bytes().splitlines()

    def test_missing_duplicate_and_interleaved_workers_rejected(self):
        rows = self.lines
        self.assertEqual(len(compare(rows)), 128)
        for damaged in (rows[3:], rows[:-1], rows[:1] + rows[2:], rows[:2] + rows[1:],
                        rows[:1] + rows[3:4] + rows[1:], rows[:3] + rows):
            with self.assertRaises(ValueError):
                compare(damaged)

    def test_recorded_time_must_include_every_prediction_but_fit_worker(self):
        i = next(i for i, line in enumerate(self.lines) if line.endswith(b" true"))
        fields = self.lines[i + 1].split()
        for nanos in [int(fields[-1]) - 1, int(fields[5]) + 1]:
            rows = self.lines.copy()
            rows[i + 2] = rows[i + 2].rsplit(b" ", 1)[0] + b" " + str(nanos).encode()
            with self.assertRaisesRegex(ValueError, "prediction work or timing"):
                compare(rows)

    def test_rating_reuse_and_random_sequence_are_part_of_the_comparison(self):
        i = next(i for i, line in enumerate(self.lines) if line.endswith(b" true")) + 2
        for field, message in [(5, "randomness changed"), (7, "prediction work or timing")]:
            rows = self.lines.copy()
            fields = rows[i].split()
            fields[field] = str(int(fields[field]) + 1).encode()
            rows[i] = b" ".join(fields)
            with self.assertRaisesRegex(ValueError, message):
                compare(rows)
