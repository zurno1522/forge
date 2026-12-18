import json
import os
import signal
from pathlib import Path
import subprocess
import sys
from unittest.mock import patch

from campaign import checksum_name, open_campaign, supervise_one
from schedule import build_schedule, digest, load_json
from service_scope import exclusive_root, host_identity
from test_run_slot import SlotFixture


class ManagedCampaignTest(SlotFixture):
    def setUp(self):
        super().setUp()
        self.configure("v2-normal")
        self.config = load_json(self.work / "config.json")
        self.schedule = build_schedule(self.plan)
        self.candidate, self.control = self.schedule["slots"][:2]
        self.root = self.work / "runs"
        self.root.mkdir()
        self.base = self.root / digest(self.plan)
        self.active = self.root / "active"
        self.first = self.base / self.candidate["id"]
        self.checksum = self.root / "receipts" / checksum_name(self.candidate["id"])
        self.groups = self.work / "groups"
        self.groups.mkdir()
        self.enterContext(patch("service_scope.CGROUP", self.groups))
        self.scope = self.make_scope("first")
        self.events = self.groups / self.scope["unit"] / "cgroup.events"
        self.assertEqual(self.reopen(), [])

    def make_scope(self, name):
        group = self.groups / f"forge-benchmark-{name}.service"
        group.mkdir()
        (group / "cgroup.events").write_text("populated 1\n")
        return {"unit": group.name, "group": "/" + group.name, "host": host_identity(),
                "parentInode": self.groups.stat().st_ino, "device": group.stat().st_dev,
                "inode": group.stat().st_ino, "invocation": "f" * 32}

    def reopen(self):
        with exclusive_root(self.root):
            return open_campaign(self.root, self.plan, self.config, self.schedule, .05, managed=True)

    def play(self, slot, scope):
        with exclusive_root(self.root):
            return supervise_one(self.root, self.plan, self.config, self.base.name, slot, scope)

    def interrupt(self, slot):
        self.active.write_text(json.dumps({"version": "COMMANDER_SERVICE_MARKER_V1",
                                          "planDigest": self.base.name, "slot": slot["id"],
                                          "serviceScope": self.scope}))

    def test_recovery_before_receipt_preserves_released_start_and_continues_same_plan(self):
        self.play(self.candidate, self.scope)
        self.interrupt(self.candidate)
        self.checksum.unlink()
        receipt = self.first / "attempt.json"
        receipt.unlink()
        with self.assertRaisesRegex(ValueError, "still owns"):
            self.reopen()
        self.assertTrue(self.active.exists())
        self.assertFalse(receipt.exists())
        self.events.write_text("populated 0\n")
        failed, = self.reopen()
        self.assertEqual((failed["status"], failed["startingSeat"], failed["winnerSeat"]),
                         ("SUPERVISOR_FAILURE", 1, None))
        self.assertFalse(self.active.exists())
        original = receipt.read_bytes()
        control = self.play(self.control, self.make_scope("second"))
        self.assertEqual(control["status"], "NORMAL")
        self.assertEqual(self.reopen(), [failed, control])
        self.assertEqual(receipt.read_bytes(), original)
        with self.assertRaisesRegex(ValueError, "supervision"):
            open_campaign(self.root, self.plan, self.config, self.schedule, .05)

    def test_supervisor_killed_before_checksum_link_keeps_published_game(self):
        self.check_link_interruption(linked=False)

    def test_supervisor_killed_after_checksum_link_preserves_original_checksum(self):
        self.check_link_interruption(linked=True)

    def check_link_interruption(self, *, linked):
        link = os.link
        slot = self.candidate
        key = slot["id"]
        checksum = self.root / "receipts" / checksum_name(key)
        scope = self.make_scope("linked" if linked else "pending")

        def interrupt(source, target):
            if target == checksum:
                if linked:
                    link(source, target)
                os.kill(os.getpid(), signal.SIGKILL)
            return link(source, target)

        # Only the real supervisor fork reaches this publication point.
        with patch("os.link", side_effect=interrupt), self.assertRaisesRegex(RuntimeError, "supervisor"):
            self.play(slot, scope)
        receipt = self.base / key / "attempt.json"
        saved = receipt.read_bytes()
        self.assertTrue(self.active.exists())
        self.assertEqual(checksum.exists(), linked)
        original_inode = checksum.stat().st_ino if linked else None
        results = [json.loads(saved)["result"]]
        self.assertEqual(results[0]["status"], "NORMAL")
        (self.groups / scope["unit"] / "cgroup.events").write_text("populated 0\n")
        stray = self.root / "receipts" / "unexpected"
        stray.touch()
        with self.assertRaisesRegex(ValueError, "inventory"):
            self.reopen()
        self.assertTrue(self.active.exists())
        stray.unlink()
        self.assertEqual(self.reopen(), results)
        self.assertFalse(self.active.exists())
        self.assertEqual(receipt.read_bytes(), saved)
        if linked:
            self.assertEqual(checksum.stat().st_ino, original_inode)

    def test_crash_after_receipt_finishes_checksum_once_and_rejects_changed_scope(self):
        result = self.play(self.candidate, self.scope)
        self.interrupt(self.candidate)
        self.checksum.unlink()
        before = (self.first / "attempt.json").read_bytes()
        self.events.write_text("populated 0\n")
        self.assertEqual(self.reopen(), [result])
        saved = self.checksum.stat().st_ino
        self.interrupt(self.candidate)
        self.assertEqual(self.reopen(), [result])
        self.assertEqual(self.checksum.stat().st_ino, saved)
        self.assertEqual((self.first / "attempt.json").read_bytes(), before)
        path = self.first / "assignment.json"
        assignment = load_json(path)
        assignment["serviceScope"]["unit"] = "forge-benchmark-replaced.service"
        path.write_text(json.dumps(assignment))
        with self.assertRaisesRegex(ValueError, "receipt"):
            self.reopen()

    def test_staging_loss_consumes_only_next_slot_and_never_bypasses_changed_history(self):
        result = self.play(self.candidate, self.scope)
        self.interrupt(self.control)
        self.events.write_text("populated 0\n")
        original = self.checksum.read_bytes()
        self.checksum.write_text("null")
        with self.assertRaisesRegex(ValueError, "receipt"):
            self.reopen()
        self.assertTrue(self.active.exists())
        self.assertFalse((self.base / self.control["id"]).exists())
        self.checksum.write_bytes(original)
        previous, lost = self.reopen()
        self.assertEqual(previous, result)
        self.assertEqual((lost["id"], lost["status"], lost["startingSeat"]),
                         (self.control["id"], "SUPERVISOR_FAILURE", None))
        self.assertEqual(self.reopen(), [previous, lost])

    def test_refuse_unknown_order_and_missing_published_receipt(self):
        self.events.write_text("populated 0\n")
        self.interrupt(self.control)
        with self.assertRaisesRegex(ValueError, "order"):
            self.reopen()
        self.active.unlink()
        self.play(self.candidate, self.scope)
        self.interrupt(self.candidate)
        (self.first / "attempt.json").unlink()
        with self.assertRaisesRegex(ValueError, "lost its published"):
            self.reopen()
        self.assertTrue(self.active.exists())

    def test_invalid_service_never_falls_back_to_local_and_manual_recovery_is_refused(self):
        command = [sys.executable, "-B", str(Path(__file__).with_name("campaign.py")),
                   "plan.json", "config.json", "other", "--alpha", ".05", "--service-unit", "unbound"]
        job = subprocess.run(command, cwd=self.work, capture_output=True, text=True, timeout=10)
        self.assertEqual(job.returncode, 2)
        self.assertFalse(any((self.work / "other").iterdir()))
        self.interrupt(self.candidate)
        self.events.write_text("populated 0\n")
        manual = subprocess.run([sys.executable, "-B", str(Path(__file__).with_name("run_slot.py")),
                                 "plan.json", "config.json", self.candidate["id"], "runs", "--recover"],
                                cwd=self.work, capture_output=True, text=True, timeout=10)
        self.assertEqual(manual.returncode, 2)
        self.assertIn("campaign recovery", manual.stderr)
        self.assertTrue(self.active.exists())
