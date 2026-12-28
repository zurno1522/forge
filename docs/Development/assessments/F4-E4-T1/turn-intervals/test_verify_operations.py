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
