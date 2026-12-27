from dataclasses import replace
from pathlib import Path
import shutil
import tempfile
import unittest

from turn_cost import Row, VMS, SEEDS, compare, read_turn


class TurnCost(unittest.TestCase):
    def setUp(self):
        self.rows = []
        for vm in VMS:
            for seed in SEEDS:
                for order in (0, 1):
                    active = (seed + order + int(vm.endswith("B"))) % 2
                    mode = "stock" if vm.startswith("stock") else ("active" if active else "dormant")
                    value = {"stock": 10, "active": 13, "dormant": 11}[mode] + order * 5
                    if seed < 0:
                        value += 100 if mode == "active" else 0
                    self.rows.append(Row(vm, seed, order, mode, value * 10**6, value * 2 * 10**6,
                                         1000, 3, seed, [12, 14, 12, 12],
                                         [232, 8, 2] if mode == "active" else []))

    def test_same_order_control_and_reverse_order_pairing_exclude_warmup_cost(self):
        report = compare(reversed(self.rows))
        self.assertEqual(report["active - stock"]["cpu"]["minMs"], 3)
        self.assertEqual(report["dormant - stock"]["wall"]["maxMs"], 2)
        self.assertEqual(report["active - dormant"]["cpu"],
                         dict(n=24, medianMs=2, medianAbsMs=5, minMs=-3, maxMs=7, positive=12))
        self.assertEqual(report["stock at active position - other stock"]["wall"]["medianAbsMs"], 10)

    def test_warmup_still_must_agree_on_rng_defender_and_seat_activity(self):
        for change in [dict(nextRandom=99), dict(defender=1), dict(calls=[14, 12, 12, 12])]:
            with self.subTest(change=change), self.assertRaisesRegex(ValueError, "behavior"):
                compare([replace(self.rows[0], **change)] + self.rows[1:])

    def test_missing_duplicate_and_invalid_timing_evidence(self):
        with self.assertRaisesRegex(ValueError, "incomplete"):
            compare(self.rows[:-1])
        with self.assertRaisesRegex(ValueError, "duplicate"):
            compare(self.rows[1:] + self.rows[1:2])
        for change in [dict(cpu=0), dict(wall=999), dict(mode="stock"), dict(capture=[])]:
            with self.subTest(change=change), self.assertRaises(ValueError):
                compare([replace(self.rows[0], **change)] + self.rows[1:])

    def test_reject_changed_payment_or_trigger_order_with_same_phase_and_activity(self):
        with tempfile.TemporaryDirectory() as root:
            folder = Path(root) / "studyA/-3_0"
            shutil.copytree(Path(__file__).parent / "capture/single", folder)
            path = folder / "progress.jsonl"
            path.write_text(path.read_text().replace("single/", "-3_0/"))
            (folder / "cost.txt").write_text("active 123456 2000000000\n")
            self.assertEqual(read_turn(Path(root), "studyA", -3, 0).capture, [232, 8, 2])
            path = folder / "outcome.txt"
            events = path.read_text()
            for changed in (events.replace("TAP Hinterland Harbor", "TAP Forest"),
                            events.replace("RESOLVE Elvish Visionary false\nTRIGGER Elvish Visionary",
                                           "TRIGGER Elvish Visionary\nRESOLVE Elvish Visionary false")):
                path.write_text(changed)
                with self.assertRaisesRegex(ValueError, "event order"):
                    read_turn(Path(root), "studyA", -3, 0)
            path.write_text(events)
            path = folder / "edges.txt"
            path.write_text(path.read_text().replace("play 2\n", "play 3\n", 2))
            with self.assertRaisesRegex(ValueError, "action sequence"):
                read_turn(Path(root), "studyA", -3, 0)
