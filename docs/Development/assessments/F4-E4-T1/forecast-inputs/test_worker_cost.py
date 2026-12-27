from pathlib import Path
import unittest

from worker_cost import compare, reverse_repeat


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

    def test_cpu_window_must_fit_worker_and_cover_prediction(self):
        rows = Path(__file__).with_name("worker-cpu.txt").read_bytes().splitlines()
        results = reverse_repeat(rows, self.lines)
        self.assertEqual(len(results), 128)
        fields = rows[2].split()
        duration, elapsed = map(int, (rows[1].split()[5], rows[1].split()[-1]))
        for cpu, wall in [(0, duration), (duration, duration - 1),
                          (1, elapsed - 1), (1, duration + 1)]:
            bad = b" ".join(fields[:-2] + [str(cpu).encode(), str(wall).encode()])
            with self.assertRaisesRegex(ValueError, "inconsistent callback clocks"):
                compare(rows[:2] + [bad] + rows[3:], cpu=True)

    def test_replay_requires_reversed_jvms_and_same_experiment(self):
        rows = Path(__file__).with_name("worker-cpu.txt").read_bytes().splitlines()
        half = len(rows) // 2
        with self.assertRaisesRegex(ValueError, "study-first"):
            reverse_repeat(rows[half:] + rows[:half], self.lines)
        # Consistent within this replay, divergent from the prior run.
        changed = []
        for line in rows:
            if line.startswith(b"WORKER_END "):
                fields = line.split()
                fields[5] = str(int(fields[5]) + 1).encode()
                line = b" ".join(fields)
            changed.append(line)
        with self.assertRaisesRegex(ValueError, "replay changed randomness"):
            reverse_repeat(changed, self.lines)
