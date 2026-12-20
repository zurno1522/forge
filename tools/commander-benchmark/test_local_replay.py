import json
import subprocess
import sys
from pathlib import Path
from unittest.mock import patch
from zipfile import ZipFile

import local_replay
from schedule import digest
from service_scope import exclusive_root
from test_run_slot import SlotFixture


class LocalReplayTest(SlotFixture):
    def test_partial_upload_keeps_timeout_evidence_separate_from_missing_games(self):
        self.configure("v2-timeout")
        self.run_attempt()
        runs = self.work / "runs"
        directory = runs / digest(self.plan) / "0/0/candidate"
        child = (directory / "child.jsonl").read_bytes()
        self.assertTrue(child.endswith(b'{"partial":'))
        inspection = {"participants": [{"deck": json.loads(Path(f["path"]).read_text())}
                                       for f in self.files.values()]}
        (self.work / "inspection.json").write_text(json.dumps(inspection))
        archive = local_replay.pack(self.work, runs, self.work / "plan.json")
        with ZipFile(archive) as output:
            statuses = json.loads(output.read("report.json"))["arms"]["candidate"]["statuses"]
            self.assertEqual(statuses, {"TIMEOUT": 1, "MISSING_RECEIPT": 3})
            self.assertEqual(output.read("runs/0/0/candidate/child.jsonl"), child)
            self.assertEqual(output.read("runs/0/0/candidate/attempt.json"), (directory / "attempt.json").read_bytes())
            self.assertFalse(any(path.endswith(("config.json", ".log", ".jar")) for path in output.namelist()))
        with self.assertRaises(FileExistsError):
            local_replay.pack(self.work, runs, self.work / "plan.json")

    def test_campaign_upload_preserves_checksums_and_rejects_changed_attempts(self):
        self.configure("normal")
        inspection = {"participants": [{"deck": json.loads(Path(f["path"]).read_text())}
                                       for f in self.files.values()]}
        (self.work / "inspection.json").write_text(json.dumps(inspection))
        plan = self.work / "plan.json"
        runs = self.work / "idle"
        subprocess.run([sys.executable, "-B", local_replay.TOOLS / "campaign.py", plan,
                        self.work / "config.json", runs, "--alpha", "0.05", "--max-games", "2"],
                       capture_output=True, check=True, timeout=15)
        with ZipFile(local_replay.pack(self.work, runs, plan)) as archive:
            for arm in ("candidate", "control"):
                name = f"receipts/0-0-{arm}.json"
                self.assertEqual(archive.read(name), (runs / name).read_bytes())
        path = runs / digest(self.plan) / "0/0/control/attempt.json"
        attempt = json.loads(path.read_text())
        attempt["process"]["userCpuSeconds"] += 1
        path.write_text(json.dumps(attempt))
        with self.assertRaisesRegex(ValueError, "changed campaign receipt"):
            local_replay.pack(self.work, runs, plan)

    def test_pack_refuses_live_or_unresolved_sessions(self):
        runs = self.work / "runs"
        runs.mkdir()
        self.configure("normal")
        with exclusive_root(runs), self.assertRaises(BlockingIOError):
            local_replay.pack(self.work, runs, self.work / "plan.json")
        (runs / "active").touch()
        with self.assertRaisesRegex(ValueError, "active attempt"):
            local_replay.pack(self.work, runs, self.work / "plan.json")
        self.assertFalse(list(self.work.glob("*.zip")))

    def test_replay_binds_local_build_and_refuses_printing_drift(self):
        source = Path(__file__).resolve().parents[2] / "docs/Development/assessments/F4-E2-T1"
        reference = json.loads((source / "repaired-owner-block.json").read_text())
        original = local_replay.prepare_first_run.DECKS
        rows = reference["deckFiles"]
        decks = {key: {"printingsDigest": art} for key, _, art in rows.values()}

        def inspect(work):
            paths = local_replay.prepare_first_run.DECKS
            self.assertEqual([rows[p.name][0] for p in paths], reference["plan"]["decks"])
            work.mkdir()
            (work / "config.json").write_text(json.dumps({"deckFiles": decks}))
            (work / "plan.json").write_text(json.dumps({"decks": list(decks), "executionConfigDigest": "c" * 64}))

        with patch.object(local_replay.prepare_first_run, "prepare", inspect):
            local_replay.prepare(self.work / "accepted", source)
            replay = json.loads((self.work / "accepted/challenge.json").read_text())
            self.assertEqual(replay, dict(reference["plan"], executionConfigDigest="c" * 64))
            decks[replay["decks"][0]]["printingsDigest"] = "0" * 64
            with self.assertRaisesRegex(ValueError, "printings"):
                local_replay.prepare(self.work / "rejected", source)
        self.assertIs(original, local_replay.prepare_first_run.DECKS)
        self.assertFalse((self.work / "rejected/challenge.json").exists())
