from hashlib import sha256
from pathlib import Path
import shutil
import tempfile
import unittest

from verify_operations import verify_fixture
from worker_game import bound_calls, breakdown


class WorkerGame(unittest.TestCase):
    def setUp(self):
        tmp = tempfile.TemporaryDirectory()
        self.addCleanup(tmp.cleanup)
        self.root = Path(tmp.name) / "mixed"
        shutil.copytree(Path(__file__).parent / "waits/examples/mixed", self.root)
        self.hashes = (self.root / "edges.sha256").read_text().split()
        self.bind()

    def bind(self):
        hashes = [sha256((self.root / name).read_bytes()).hexdigest()
                  for name in ("edges.sha256", "waits.txt")]
        (self.root / "waits.sha256").write_bytes((" ".join(hashes) + "\n").encode())

    def test_only_calls_from_turns_without_a_picker_are_charged_to_their_seats(self):
        turns = verify_fixture(self.root)["turns"]
        _, calls = bound_calls(self.root, self.hashes)
        report = breakdown(turns, calls)
        self.assertEqual(report["allTurns"]["getOutcomes"], {"RETURNED": 23})
        quiet = report["noPicker"]
        self.assertEqual(quiet["evaluationsPerCall"], {0: 19, 1: 14})
        self.assertEqual(quiet["priorityNanos"], turns[1]["activity"]["priority"])
        self.assertEqual(quiet["longest"]["turn"], 2)
        self.assertEqual(quiet["priority"]["p95Nanos"],
                         sorted(c["priorityNanos"] for c in calls if c["turn"] == 2)[-2])
        seats = report["noPickerBySeat"]
        self.assertEqual([seats[i]["withWorker"]["calls"] for i in seats], [0, 8, 6, 0])
        self.assertIsNone(seats[1]["withWorker"]["medianNanos"])
        self.assertEqual(seats[2]["withoutWorker"]["totalNanos"], 0)
        self.assertEqual(sum(s["controllerNanos"].get("wait", 0) for s in seats.values()),
                         quiet["controllerNanos"]["wait"])
        turns[1]["priorityNanosBySeat"][0] += 1
        turns[1]["priorityNanosBySeat"][1] -= 1
        with self.assertRaisesRegex(ValueError, "turn or seat"):
            breakdown(turns, calls)

    def test_foreign_receipt_or_changed_worker_id_cannot_reuse_a_binding(self):
        with self.assertRaisesRegex(ValueError, "foreign"):
            bound_calls(self.root, ["0"*64, *self.hashes[1:]])
        path = self.root / "waits.txt"
        data = path.read_bytes()
        # A well-formed file with a different worker ID still parses against the same edges.
        line = next(line for line in data.splitlines() if line.startswith(b"E "))
        path.write_bytes(data.replace(line, b"E 999999 " + line.split(b" ", 2)[2]))
        with self.assertRaisesRegex(ValueError, "foreign"):
            bound_calls(self.root, self.hashes)
        self.bind()
        self.assertEqual(len(bound_calls(self.root, self.hashes)[1]), 83)
        path.write_bytes(data.rstrip())
        self.bind()
        with self.assertRaisesRegex(ValueError, "incomplete"):
            bound_calls(self.root, self.hashes)

    def test_quiet_turn_totals_exclude_busy_search_turn_and_reconcile_land(self):
        turns = verify_fixture(self.root)["turns"]
        _, calls = bound_calls(self.root, self.hashes)
        report = breakdown(turns, calls)
        only, = report["topNoPickerTurnsByOtherNanos"]
        self.assertEqual(only["turn"], 2)
        self.assertEqual(only["otherNanos"], report["noPicker"]["otherNanos"])
        self.assertEqual(only["otherNanos"]["land"], 1317623245 - 1317252764)
        self.assertEqual(sum(only["otherNanos"].values()), report["noPicker"]["controllerNanos"]["other"])
        turns[1]["landWithinPriority"] += 1
        with self.assertRaisesRegex(ValueError, "land duration"):
            breakdown(turns, calls)
