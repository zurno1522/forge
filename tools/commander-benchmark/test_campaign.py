import json
import os
from pathlib import Path
import signal
import subprocess
import sys
import time

from report import analyze, collect_attempts
from schedule import build_schedule, digest
from test_run_slot import SlotFixture


class CampaignTest(SlotFixture):
    def command(self, *args, runs="runs", alpha=".05"):
        return [sys.executable, "-B", str(Path(__file__).with_name("campaign.py")),
                "plan.json", "config.json", runs, "--alpha", alpha, *args]

    def launch(self, *args, code=0, **kwargs):
        job = subprocess.run(self.command(*args, **kwargs), cwd=self.work, capture_output=True,
                             text=True, timeout=15)
        self.assertEqual(job.returncode, code, job.stderr + job.stdout)
        if code == 2:
            return job.stderr
        return [json.loads(line) for line in job.stdout.splitlines()]

    @property
    def base(self):
        return self.work / "runs" / digest(self.plan)

    def test_resumed_schedule_matches_uninterrupted_order_receipts_and_report(self):
        self.configure("normal")
        first = self.launch("--max-games", "2")
        self.assertEqual(first[-1]["nextSlot"], "0/1/control")
        self.assertEqual(first[-1]["analysis"]["arms"]["control"]["unknown"], 3)
        receipts = {p: (p.stat().st_ino, p.read_bytes()) for p in self.base.glob("*/*/*/attempt.json")}
        self.assertEqual(len(receipts), 2)
        self.assertIn("campaign", self.run_attempt("0/1/control").stderr)
        rest = self.launch()
        whole = self.launch(runs="whole")
        self.assertEqual(first[:-1] + rest[:-1], whole[:-1])
        self.assertEqual([r["id"] for r in whole[:-1]], [s["id"] for s in build_schedule(self.plan)["slots"]])
        self.assertEqual(rest[-1]["analysis"], whole[-1]["analysis"])
        self.assertEqual(rest[-1]["analysis"], analyze(self.plan, collect_attempts(self.plan, self.work / "runs"), .05))
        self.assertEqual(rest[-1]["remaining"], 0)
        self.assertEqual(self.launch()[-1]["newAttempts"], 0)
        for path, original in receipts.items():
            self.assertEqual((path.stat().st_ino, path.read_bytes()), original)

    def test_no_launch_after_elapsed_admission_budget_or_changed_inputs(self):
        self.configure("normal")
        paused = self.launch("--minutes", "1e-15")
        self.assertEqual(paused[-1]["reason"], "TIME_LIMIT")
        self.assertEqual(paused[-1]["attempted"], 0)
        self.assertIn("changed", self.launch(alpha=".1", code=2))
        changed = dict(self.plan, condition="H/H")
        (self.work / "plan.json").write_text(json.dumps(changed))
        self.assertIn("changed", self.launch(code=2))
        self.configure("normal")
        (self.work / "a").write_text("{}")
        self.assertIn("frozen input differs", self.launch(code=2))
        self.assertFalse((self.base / "0").exists())

    def test_quarantine_before_and_after_publication_and_validate_prior_evidence(self):
        self.configure("normal")
        self.launch("--max-games", "1")
        first = self.base / "0/0/candidate"
        receipt = first / "attempt.json"
        original = receipt.read_bytes()
        active = self.work / "runs/active"
        active.write_text("unverified")
        self.assertIn("active", self.launch(code=2))
        self.assertEqual(receipt.read_bytes(), original)
        receipt.unlink()
        self.assertIn("active", self.launch(code=2))
        active.unlink()
        self.assertIn("reserved", self.launch(code=2))
        changed = json.loads(original)
        changed["result"]["winnerSeat"] = 1
        receipt.write_text(json.dumps(changed))
        self.assertIn("outcome differs", self.launch(code=2))
        changed = json.loads(original)
        changed["result"]["status"] = "CHILD_FAILURE"
        changed["result"].update(outcome=None, winnerSeat=None)
        receipt.write_text(json.dumps(changed))
        self.assertIn("successful exit", self.launch(code=2))
        receipt.write_bytes(original)
        (first / "child.jsonl").write_text("")
        self.assertIn("child evidence", self.launch(code=2))
        self.assertFalse((self.base / "0/0/control").exists())

    def test_loss_of_last_slot_directory_cannot_repeat_a_completed_game(self):
        self.configure("normal")
        self.launch("--max-games", "2")
        last = self.base / "0/0/control"
        last.rename(self.work / "displaced")
        self.assertIn("receipt", self.launch("--max-games", "1", code=2))
        self.assertFalse(last.exists())
        self.assertFalse((self.base / "0/1").exists())

    def test_plausible_resource_edit_stops_admission_before_next_game(self):
        self.configure("normal")
        self.launch("--max-games", "1")
        path = self.base / "0/0/candidate/attempt.json"
        receipt = json.loads(path.read_bytes())
        receipt["process"]["userCpuSeconds"] += 1
        path.write_text(json.dumps(receipt))
        self.assertIn("receipt", self.launch("--max-games", "1", code=2))
        self.assertFalse((self.base / "0/0/control").exists())

    def test_no_overwrite_or_reordering_after_a_gap_in_receipts(self):
        self.configure("normal")
        self.launch("--max-games", "2")
        (self.base / "0/0/candidate/attempt.json").unlink()
        self.assertIn("launch order", self.launch(code=2))
        self.assertFalse((self.base / "0/1").exists())

    def test_interrupt_finishes_current_game_and_excludes_second_controller(self):
        self.configure("pause-control")
        slot = self.base / "0/0/candidate"
        with subprocess.Popen(self.command(), cwd=self.work, stdout=subprocess.PIPE, stderr=subprocess.PIPE,
                              text=True, start_new_session=True) as job:
            try:
                deadline = time.monotonic() + 5
                while not (slot / "in-game").exists() and time.monotonic() < deadline and job.poll() is None:
                    time.sleep(.01)
                self.assertTrue((slot / "in-game").exists())
                os.killpg(job.pid, signal.SIGINT)
                self.assertIn("temporarily unavailable", self.launch(code=2))
            finally:
                if slot.exists():
                    (slot / "finish").touch()
            stdout, stderr = job.communicate(timeout=10)
        self.assertEqual(job.returncode, 0, stderr)
        row, summary = map(json.loads, stdout.splitlines())
        self.assertEqual(row["status"], "NORMAL")
        self.assertEqual(summary["reason"], "PAUSE_REQUESTED")
        self.assertEqual(summary["nextSlot"], "0/0/control")
        self.assertFalse((slot.parent / "control").exists())

    def test_failure_to_publish_checksum_retains_marker_and_receipt(self):
        self.configure("pause-control")
        slot = self.base / "0/0/candidate"
        with subprocess.Popen(self.command(), cwd=self.work, stdout=subprocess.PIPE, stderr=subprocess.PIPE,
                              text=True) as job:
            deadline = time.monotonic() + 5
            while not (slot / "in-game").exists() and time.monotonic() < deadline and job.poll() is None:
                time.sleep(.01)
            self.assertTrue((slot / "in-game").exists())
            (self.work / "runs/receipts").rmdir()
            (slot / "finish").touch()
            _, stderr = job.communicate(timeout=10)
        self.assertEqual(job.returncode, 2, stderr)
        self.assertTrue((self.work / "runs/active").exists())
        self.assertEqual(json.loads((slot / "attempt.json").read_bytes())["result"]["status"], "NORMAL")
        self.assertIn("active", self.launch(code=2))
        self.assertFalse((slot.parent / "control").exists())

    def test_interrupted_outcomes_remain_unknown_without_retry(self):
        self.configure("v2-timeout")
        self.assertEqual(self.launch("--max-games", "1")[0]["status"], "TIMEOUT")
        second, summary = self.launch("--max-games", "1")
        self.assertEqual(second["id"], "0/0/control")
        for arm in summary["analysis"]["arms"].values():
            self.assertEqual(arm["statuses"], {"TIMEOUT": 1, "MISSING_RECEIPT": 3})
            self.assertEqual(arm["unknown"], 4)
            self.assertEqual(arm["unknownStarts"], 3)

    def test_invalid_evidence_pauses_for_inspection(self):
        self.configure("wrong-seat")
        result, summary = self.launch(code=1)
        self.assertEqual(result["status"], "INVALID_EVIDENCE")
        self.assertEqual(summary["reason"], "INSPECT_FAILURE")
        self.assertEqual(summary["remaining"], 7)

    def test_controller_loss_leaves_live_supervisor_in_charge_until_receipt(self):
        self.configure("pause-control")
        # An external test subreaper waits for the orphaned supervisor. The
        # replacement controller must be locked out until that supervisor exits.
        driver = """
import os, subprocess, sys, time
from pathlib import Path
cmd = sys.argv[2:]
sys.path.insert(0, str(Path(cmd[2]).parent))
from process_boundary import become_subreaper
become_subreaper()
slot = Path('runs') / sys.argv[1] / '0/0/candidate'
controller = subprocess.Popen(cmd)
try:
    limit = time.monotonic() + 5
    while not (slot / 'in-game').exists():
        if controller.poll() is not None or time.monotonic() > limit:
            raise RuntimeError('game did not start')
        time.sleep(.01)
finally:
    controller.kill()
    controller.wait()
retry = subprocess.run(cmd, capture_output=True)
if retry.returncode != 2 or b'temporarily unavailable' not in retry.stderr:
    raise RuntimeError('live supervisor lost the admission lock')
(slot / 'finish').touch()
if os.waitpid(-1, 0)[1] != 0:
    raise RuntimeError('supervisor failed')
"""
        boundary = Path(__file__).with_name("process_boundary.py")
        job = subprocess.run([sys.executable, str(boundary), "--wall-seconds", "9", "--cleanup-seconds", "3",
                              "--", sys.executable, "-c", driver, digest(self.plan), *self.command()],
                             cwd=self.work, capture_output=True, text=True, timeout=15, check=True)
        self.assertEqual(json.loads(job.stdout)["exitCode"], 0, job.stderr)
        self.assertFalse((self.work / "runs/active").exists())
        summary = self.launch("--minutes", "1e-15")[-1]
        self.assertEqual(summary["nextSlot"], "0/0/control")
        self.assertEqual(summary["analysis"]["arms"]["candidate"]["verifiedGames"], 1)

    def test_parallel_workers_match_serial_analysis_and_resume_across_worker_counts(self):
        self.configure("normal")
        first = self.launch("--workers", "2", "--max-games", "3")
        self.assertEqual(first[-1]["reason"], "GAME_LIMIT")
        self.assertEqual(first[-1]["attempted"], 3)
        self.assertEqual(first[-1]["nextSlot"], "0/1/candidate")
        self.assertFalse(any((self.work / "runs/active-slots").iterdir()))
        # Resume with a different worker count (1) and finish the schedule.
        rest = self.launch("--workers", "1")
        self.assertEqual(rest[-1]["remaining"], 0)
        # Compare against a fresh 3-worker parallel run and a serial run.
        parallel = self.launch("--workers", "3", runs="parallel")
        serial = self.launch(runs="serial")
        self.assertEqual(rest[-1]["analysis"], serial[-1]["analysis"])
        self.assertEqual(parallel[-1]["analysis"], serial[-1]["analysis"])
        self.assertEqual(parallel[-1]["remaining"], 0)
        self.assertEqual(
            analyze(self.plan, collect_attempts(self.plan, self.work / "parallel"), .05),
            serial[-1]["analysis"],
        )

    def test_parallel_interrupt_drains_in_flight_slots_without_launching_more(self):
        self.configure("pause-control")
        slots = [self.base / "0/0/candidate", self.base / "0/0/control"]
        with subprocess.Popen(self.command("--workers", "2"), cwd=self.work, stdout=subprocess.PIPE,
                              stderr=subprocess.PIPE, text=True, start_new_session=True) as job:
            try:
                deadline = time.monotonic() + 5
                while (not all((s / "in-game").exists() for s in slots)
                       and time.monotonic() < deadline and job.poll() is None):
                    time.sleep(.01)
                self.assertTrue(all((s / "in-game").exists() for s in slots))
                os.killpg(job.pid, signal.SIGINT)
                time.sleep(.05)
            finally:
                for s in slots:
                    if s.exists():
                        (s / "finish").touch()
            stdout, stderr = job.communicate(timeout=10)
        self.assertEqual(job.returncode, 0, stderr)
        rows = [json.loads(line) for line in stdout.splitlines()]
        summary = rows[-1]
        self.assertEqual(summary["reason"], "PAUSE_REQUESTED")
        self.assertEqual(summary["attempted"], 2)
        self.assertEqual(summary["nextSlot"], "0/1/control")
        self.assertFalse((self.base / "0/1").exists())
        self.assertFalse(any((self.work / "runs/active-slots").iterdir()))

    def test_parallel_quarantines_stranded_marker_and_rejects_service_unit(self):
        self.configure("normal")
        self.assertIn("local mode only", self.launch("--workers", "2", "--service-unit", "bench.service", code=2))
        self.assertIn("workers >= 1", self.launch("--workers", "0", code=2))
        self.launch("--workers", "2", "--max-games", "2")
        (self.work / "runs/active-slots/0-1-control.json").write_text("stranded")
        self.assertIn("active parallel attempt", self.launch("--workers", "2", code=2))
        self.assertIn("active parallel attempt", self.launch("--workers", "1", code=2))

    def test_m_vs_mv_condition_binds_value_model_sha_and_rejects_tampering(self):
        from runtime_inputs import file_hash
        mv_peer = """
import hashlib, json, pathlib, sys
args = sys.argv[1:]
model_path = None
model_seat = 0
cleaned = []
for a in args:
    if a.startswith('-Dforge.benchmark.valueModel='):
        model_path = a.split('=', 1)[1]
    elif a.startswith('-Dforge.benchmark.valueModelSeat='):
        model_seat = int(a.split('=', 1)[1])
    else:
        cleaned.append(a)
_, _, _, path, plan, slot, seed, mc, *files = cleaned
path = pathlib.Path(path)
sha = hashlib.sha256(pathlib.Path(model_path).read_bytes()).hexdigest() if model_path else None
participants, activity = [], []
for seat, name in enumerate(files, 1):
    p = dict(seat=seat, deck=json.loads(pathlib.Path(name).read_text()), profile='Default',
             startingLife=40, mcEnabled=seat==int(mc), maxOverride=False,
             attackOverride=False, properties={'test':'value'})
    if sha is not None and seat == model_seat:
        p['valueModelSha256'] = sha
    participants.append(p)
    activity.append(dict(seat=seat, search=dict(started=0, returned=0, rollouts=0,
                                                decidedByRollouts=0, returnedReasons={})))
assigned = dict(version='COMMANDER_CHILD_V2', kind='ASSIGNED', planDigest=plan, id=slot,
                seed=int(seed), participants=participants)
with path.open('x') as stream:
    print(json.dumps(assigned), file=stream, flush=True)
    path.with_name('ready').touch()
    while not path.with_name('go').exists():
        import time; time.sleep(.005)
    print(json.dumps(dict(kind='FIRST_TURN', startingSeat=1)), file=stream, flush=True)
    print(json.dumps(dict(kind='OUTCOME', outcome='WIN', winnerSeat=2, startingSeat=1, activity=activity)), file=stream)
"""
        model_file = self.work / "model.json"
        model_file.write_text('{"schemaVersion":"VALUE_GBDT_V1"}\n')
        model_entry = {"path": str(model_file), "sha256": file_hash(model_file)}
        cfg = {"version": "COMMANDER_DEV_EXECUTION_V1", "javaCommand": [sys.executable, "-c", mv_peer],
               "classPath": [{"path": str(self.jar), "sha256": file_hash(self.jar)}],
               "workingDirectory": str(self.work), "wallSeconds": 6, "gameSeconds": 3, "cleanupSeconds": 2,
               "propertiesDigest": digest({"test": "value"}), "buildFiles": [next(iter(self.files.values()))],
               "deckFiles": self.files, "valueModel": model_entry}
        self.plan["condition"] = "M/MV"
        self.plan["executionConfigDigest"] = digest(cfg)
        (self.work / "config.json").write_text(json.dumps(cfg))
        (self.work / "plan.json").write_text(json.dumps(self.plan))
        out = self.launch("--workers", "2", "--max-games", "2")
        self.assertEqual(out[-1]["attempted"], 2)
        self.assertEqual(out[-1]["analysis"]["condition"], "M/MV")
        # Tampering with the frozen valueModel file must block further launches.
        model_file.write_text('{"schemaVersion":"TAMPERED"}\n')
        self.assertIn("frozen input differs", self.launch("--workers", "1", code=2))
        # Providing valueModel on an H/M plan must be rejected.
        self.plan["condition"] = "H/M"
        self.plan["executionConfigDigest"] = digest(cfg)
        (self.work / "plan.json").write_text(json.dumps(self.plan))
        self.assertIn("only permitted with condition M/MV", self.launch(runs="bad-hm", code=2))
