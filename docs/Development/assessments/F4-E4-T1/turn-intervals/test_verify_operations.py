from hashlib import sha256
import json
from pathlib import Path
import shutil
import tempfile
import unittest

from verify_operations import verify_fixture


class OperationsCapture(unittest.TestCase):
    def setUp(self):
        root = tempfile.TemporaryDirectory()
        self.addCleanup(root.cleanup)
        self.folder = Path(root.name) / "single"
        shutil.copytree(Path(__file__).parent / "capture/operations/single", self.folder)
        self.edges = self.folder / "edges.txt"

    def rebind(self):
        hashes = [sha256((self.folder / name).read_bytes()).hexdigest()
                  for name in ("fixture", "progress.jsonl", "edges.txt")]
        (self.folder / "edges.sha256").write_text(" ".join(hashes) + "\n")

    def test_two_turns_and_partial_final_opening_partition_native_time(self):
        report = verify_fixture(self.folder)
        turns = report["turns"]
        self.assertEqual([t["activeSeat"] for t in turns], [2, 3, 4])
        self.assertEqual([t["calls"] for t in turns], [[12, 14, 12, 12], [8, 8, 9, 8], [0] * 4])
        self.assertEqual(turns[0]["entries"]["stack"], 2)
        self.assertEqual(turns[1]["entries"]["play"], 1)
        self.assertEqual(turns[2]["entries"], {})
        for turn in turns:
            self.assertTrue(turn["noPicker"])
            self.assertEqual(sum(turn["activity"].values()), turn["elapsedNanos"])
            self.assertEqual(sum(t for _, t in turn["phases"]), turn["elapsedNanos"])
        self.assertEqual(report["beforeFirstTurnNanos"] + sum(t["elapsedNanos"] for t in turns),
                         report["nativeMatchNanos"])

    def test_binding_rejects_individually_valid_but_unpaired_files(self):
        for name in ("fixture", "progress.jsonl", "edges.txt"):
            path = self.folder / name
            original = path.read_bytes()
            path.write_bytes(original.replace(b"\n", b" \n", 1))
            with self.subTest(name=name), self.assertRaisesRegex(ValueError, "foreign side file"):
                verify_fixture(self.folder)
            path.write_bytes(original)

    def test_native_end_time_disagrees_even_with_matching_file_hashes(self):
        path = self.folder / "fixture"
        terminal = json.loads(path.read_text())
        terminal["nativeMatchNanos"] += 1
        path.write_text(json.dumps(terminal) + "\n")
        self.rebind()
        with self.assertRaisesRegex(ValueError, "final progress disagrees"):
            verify_fixture(self.folder)

    def test_each_priority_needs_its_own_state_check(self):
        # Shift a state check after its priority. Totals and interval bounds still agree.
        lines = self.edges.read_text().splitlines()
        i = next(i for i, line in enumerate(lines) if line.startswith("2 ") and " enter priority " in line)
        actions = [line.split()[3:] for line in lines[i-2:i+2]]
        for j, action in enumerate(actions[2:] + actions[:2], start=i-2):
            lines[j] = " ".join(lines[j].split()[:3] + action)
        self.edges.write_text("\n".join(lines) + "\n")
        self.rebind()
        with self.assertRaisesRegex(ValueError, "state check before priority"):
            verify_fixture(self.folder)

    def test_final_turn_cannot_be_dropped_even_when_it_has_zero_calls(self):
        lines = [line for line in self.edges.read_text().splitlines() if not line.startswith("3 ")]
        header = lines[0].split()
        header[3] = str(len(lines) - 1)
        lines[0] = " ".join(header)
        self.edges.write_text("\n".join(lines) + "\n")
        self.rebind()
        with self.assertRaises(ValueError):
            verify_fixture(self.folder)


class MixedTurns(unittest.TestCase):
    source = Path(__file__).parent / "capture/operations/mixed"

    def test_real_land_search_stays_in_its_own_priority_window(self):
        report = verify_fixture(self.source)
        first, second, opening = report["turns"]
        self.assertEqual(first["calls"], [12, 14, 12, 12])
        self.assertEqual(second["calls"], [8, 8, 9, 8])
        self.assertFalse(first["noPicker"])
        self.assertEqual(first["pickerNanosBySeat"], [0, 553362059, 0, 0])
        self.assertLess(first["pickerNanosBySeat"][1], first["priorityNanosBySeat"][1])
        self.assertEqual(first["entries"]["land"], 1)
        for t in (second, opening):
            self.assertTrue(t["noPicker"])
            self.assertEqual(t["pickerNanosBySeat"], [0] * 4)
        for t in report["turns"]:
            self.assertEqual(sum(t["priorityNanosBySeat"]), t["activity"].get("priority", 0))

    def test_swapping_two_calls_preserves_counts_but_cannot_move_picker_to_another_seat(self):
        with tempfile.TemporaryDirectory() as root:
            folder = Path(root) / "mixed"
            shutil.copytree(self.source, folder)
            path = folder / "edges.txt"
            lines = [line.split() for line in path.read_text().splitlines()]
            windows = []
            for i, fields in enumerate(lines[1:], 1):
                if fields[0] != "1":
                    break
                if fields[3:5] == ["enter", "priority"]:
                    start = i
                if fields[3:5] == ["exit", "priority"]:
                    windows.append((int(fields[2]) - int(lines[start][2]), start, i, fields[5]))
            for seat, other in (("2", "3"), ("3", "2")):
                _, start, end, _ = max(w for w in windows if w[3] == seat)
                for fields in lines[start:end + 1]:
                    fields[5] = other
            path.write_text("".join(" ".join(fields) + "\n" for fields in lines))
            binding = folder / "edges.sha256"
            hashes = binding.read_text().split()
            hashes[2] = sha256(path.read_bytes()).hexdigest()
            binding.write_text(" ".join(hashes) + "\n")
            with self.assertRaisesRegex(ValueError, "acting seat priority"):
                verify_fixture(folder)
