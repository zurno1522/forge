import json
from pathlib import Path
import shutil
import tempfile
import unittest

from verify_capture import verify


class CaptureReview(unittest.TestCase):
    def setUp(self):
        tmp = tempfile.TemporaryDirectory()
        self.addCleanup(tmp.cleanup)
        self.root = Path(tmp.name) / "single"
        shutil.copytree(Path(__file__).parent / "capture/single", self.root)

    def test_real_progress_matches_both_partitions_and_distinct_turn_opening(self):
        report = verify(self.root)
        turn = report["turn"]
        self.assertEqual(turn["calls"], [12, 14, 12, 12])
        self.assertEqual(sum(turn["activity"].values()), turn["elapsedNanos"])
        self.assertEqual(sum(n for _, n in turn["phases"]), turn["elapsedNanos"])
        self.assertTrue(0 < turn["landWithinPriority"] < turn["activity"]["priority"])
        self.assertEqual(report["nextOpening"]["calls"], [0] * 4)
        self.assertEqual((report["planner"], report["fallback"]), (8, 2))

    def test_valid_but_foreign_progress_rejected(self):
        path = self.root / "progress.jsonl"
        rows = [json.loads(line) for line in path.read_text().splitlines()]
        for row in rows:
            row["id"] += "/other"
        path.write_text("".join(json.dumps(row) + "\n" for row in rows))
        with self.assertRaisesRegex(ValueError, "foreign"):
            verify(self.root)

    def test_wrong_seat_totals_or_phase_order_rejected_even_with_intact_duration(self):
        path = self.root / "edges.txt"
        text = path.read_text()
        path.write_text(text.replace("priority 2\n", "priority 3\n", 2))
        with self.assertRaisesRegex(ValueError, "priority mismatch"):
            verify(self.root)
        path.write_text(text.replace("phase DRAW ", "phase UPKEEP "))
        with self.assertRaisesRegex(ValueError, "phase sequence"):
            verify(self.root)

    def test_missing_turn_close_or_edited_progress_clock_rejected(self):
        path = self.root / "edges.txt"
        lines = path.read_text().splitlines()
        path.write_text("\n".join(lines[:-1]) + "\n")
        with self.assertRaisesRegex(ValueError, "header"):
            verify(self.root)
        last = lines[-1].split()
        last[2] = str(int(last[2]) - 1)
        path.write_text("\n".join(lines[:-1] + [" ".join(last)]) + "\n")
        with self.assertRaisesRegex(ValueError, "clock"):
            verify(self.root)
