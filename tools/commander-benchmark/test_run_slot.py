import json
import os
import signal
import select
import shutil
import time
import uuid
from unittest.mock import patch
from pathlib import Path
import subprocess
import sys
import tempfile
import unittest

from report import analyze, collect_attempts
from resource_report import summarize
from runtime_inputs import file_hash, tree_hash
from run_slot import recover_slot, run_slot
from service_scope import exclusive_root, host_identity, verify_empty
from schedule import digest
from test_schedule import pod_plan


# Protocol peer for the real scheduler/supervisor. Control the child exit and
# evidence independently so precedence and attribution can be tested.
PEER = """
import json, pathlib, sys, time
mode, _, _, _, path, plan, slot, seed, mc, *files = sys.argv[1:]
path = pathlib.Path(path)
participants = []
activity = []
for seat, name in enumerate(files, 1):
    participants.append(dict(seat=seat, deck=json.loads(pathlib.Path(name).read_text()), profile='Default',
                             startingLife=40, mcEnabled=seat==int(mc), maxOverride=False,
                             attackOverride=False, properties={'test':'value'}))
    activity.append(dict(seat=seat, search=dict(started=0, returned=0, rollouts=0,
                                                decidedByRollouts=0, returnedReasons={})))
assigned = dict(version='COMMANDER_CHILD_V1', kind='ASSIGNED', planDigest=plan, id=slot,
                seed=int(seed), participants=participants)
with path.open('x') as stream:
    if mode.startswith('v2'):
        assigned['version'] = 'COMMANDER_CHILD_V2'
    if mode.startswith('pinned'):
        assigned['version'] = 'COMMANDER_CHILD_V3'
        for participant in participants:
            name = participant['deck']['Commander'][0]['name']
            participant['resolvedPrintings'] = {'Commander': [{'request': name+'|M10|[1]', 'artIndex': 1, 'count': 1}]}
        if mode == 'pinned-other-art':
            participants[1]['resolvedPrintings']['Commander'][0]['artIndex'] = 2
    if mode == 'v2-foreign':
        assigned['id'] = 'foreign'
    print(json.dumps(assigned), file=stream, flush=True)
    if mode != 'pinned-skip-release':
        path.with_name('ready').touch()
        while not path.with_name('go').exists():
            time.sleep(.005)
    row = dict(kind='OUTCOME', outcome='WIN', winnerSeat=2, startingSeat=1, activity=activity)
    if mode == 'pinned':
        time.sleep(.025)
        row['nativeMatchNanos'] = 20000000
    if mode == 'pinned-after-release':
        participants[1]['resolvedPrintings']['Commander'][0]['artIndex'] = 2
        stream.seek(0)
        print(json.dumps(assigned), file=stream, flush=True)
    if mode.startswith(('v2', 'pinned')) and mode != 'v2-before-turn':
        print(json.dumps(dict(kind='FIRST_TURN', startingSeat=2 if mode=='v2-conflict' else 1)), file=stream, flush=True)
    if mode == 'v2-service-loss' and slot == '0/0/candidate':
        import subprocess
        detached = subprocess.Popen([sys.executable, '-c', 'import time; time.sleep(60)'], start_new_session=True)
        pending = path.with_name('detached.tmp')
        pending.write_text(str(detached.pid))
        pending.rename(path.with_name('detached'))
        time.sleep(60)
    if mode == 'pause-control':
        path.with_name('in-game').touch()
        while not path.with_name('finish').exists():
            time.sleep(.005)
    if mode in ('v2-timeout', 'v2-foreign', 'v2-before-turn', 'pinned-timeout'):
        stream.write('{"partial":')
        stream.flush()
        time.sleep(5)
    if mode == 'change-rules':
        pathlib.Path('cardsfolder/new.txt').write_text('new card')
    if mode == 'wrong-seat':
        activity[1]['search'].update(started=1, returned=1, returnedReasons={'test':1})
    print(json.dumps(row), file=stream)
sys.exit(86 if mode == 'abandon' else 0)
"""


@unittest.skipUnless(sys.platform == "linux", "Linux child supervision")
class SlotFixture(unittest.TestCase):
    def setUp(self):
        temp = tempfile.TemporaryDirectory()
        self.addCleanup(temp.cleanup)
        self.work = Path(temp.name)
        self.jar = self.work / "runtime.jar"
        self.jar.write_bytes(b"frozen runtime bytes")
        self.plan = pod_plan()
        self.files = {}
        for name in "abcd":
            path = self.work / name
            deck = {"Commander": [{"name": name, "count": 1}]}
            path.write_text(json.dumps(deck))
            self.files[digest(deck)] = {"path": str(path), "sha256": file_hash(path)}
        self.plan["decks"] = list(self.files)

    def configure(self, mode):
        # Only peers that intentionally sleep past release need a short deadline.
        # Give the supervisor time to observe normal exit even for invalid evidence.
        interrupt = mode in ("v2-timeout", "v2-before-turn", "v2-foreign")
        cfg = {"version": "COMMANDER_DEV_EXECUTION_V1", "javaCommand": [sys.executable, "-c", PEER, mode],
               "classPath": [{"path": str(self.jar), "sha256": file_hash(self.jar)}],
               "workingDirectory": str(self.work), "wallSeconds": 6, "gameSeconds": .2 if interrupt else 3, "cleanupSeconds": 2,
               "propertiesDigest": digest({"test": "value"}), "buildFiles": [next(iter(self.files.values()))],
               "deckFiles": self.files}
        if mode == "v2-service-loss":
            cfg.update(wallSeconds=60, gameSeconds=50)
        self.plan["executionConfigDigest"] = digest(cfg)
        (self.work / "config.json").write_text(json.dumps(cfg))
        (self.work / "plan.json").write_text(json.dumps(self.plan))

    def run_attempt(self, key="0/0/candidate"):
        return subprocess.run([sys.executable, str(Path(__file__).with_name("run_slot.py")), "plan.json",
                               "config.json", key, "runs"], cwd=self.work, capture_output=True, text=True, timeout=12)


class SlotTest(SlotFixture):
    def test_parent_publishes_once_and_report_retains_unobserved_assignments(self):
        self.configure("normal")
        first = self.run_attempt()
        self.assertEqual(first.returncode, 0, first.stderr)
        again = self.run_attempt()
        self.assertEqual(again.returncode, 2)
        results = collect_attempts(self.plan, self.work / "runs")
        report = analyze(self.plan, results, .05)
        self.assertEqual(report["arms"]["candidate"]["losses"], 1)
        self.assertEqual(report["arms"]["candidate"]["statuses"], {"NORMAL": 1, "MISSING_RECEIPT": 3})
        self.assertEqual(report["arms"]["control"]["unknown"], 4)

    def test_parent_prefers_reserved_exit_and_refuses_search_from_a_heuristic_seat(self):
        for mode, expected in [("abandon", "EVALUATION_ABANDONED"), ("wrong-seat", "INVALID_EVIDENCE")]:
            self.configure(mode)
            result = self.run_attempt()
            self.assertEqual(result.returncode, 1, result.stderr)
            outcome = json.loads(result.stdout)["result"]
            self.assertEqual(outcome["status"], expected)
            self.assertIsNone(outcome["winnerSeat"])

    def test_changed_card_scripts_block_launch_or_invalidate_a_completed_game(self):
        self.configure("change-rules")
        folder = self.work / "cardsfolder"
        folder.mkdir()
        card = folder / "card.txt"
        card.write_text("original")
        path = self.work / "config.json"
        cfg = json.loads(path.read_text())
        cfg["buildFiles"].append(dict(kind="DIRECTORY_TREE_V1", path=str(folder), sha256=tree_hash(folder)))
        path.write_text(json.dumps(cfg))
        self.plan["executionConfigDigest"] = digest(cfg)
        (self.work / "plan.json").write_text(json.dumps(self.plan))

        card.write_text("modified")
        refused = self.run_attempt()
        self.assertEqual(refused.returncode, 2)
        self.assertIn("frozen input differs", refused.stderr)
        self.assertFalse((self.work / "runs" / digest(self.plan) / "0/0/candidate").exists())

        card.write_text("original")
        changed = self.run_attempt()
        self.assertEqual(changed.returncode, 1, changed.stderr)
        receipt = json.loads(changed.stdout)
        self.assertIn("frozen input differs", receipt["error"])
        self.assertEqual(receipt["result"]["status"], "INVALID_EVIDENCE")
        self.assertIsNone(receipt["result"]["winnerSeat"])

    def test_active_marker_prevents_launch_without_consuming_the_waiting_slot(self):
        self.configure("normal")
        base = self.work / "runs" / digest(self.plan)
        base.mkdir(parents=True)
        (base.parent / "active").write_text("older unresolved attempt")
        self.assertEqual(self.run_attempt().returncode, 2)
        self.assertFalse((base / "0/0/candidate").exists())
        self.assertEqual((base.parent / "active").read_text(), "older unresolved attempt")

    def test_first_turn_survives_timeout_only_after_verified_assignment_and_event(self):
        for mode, status, start in [
                ("v2-normal", "NORMAL", 1), ("v2-timeout", "TIMEOUT", 1),
                ("v2-before-turn", "TIMEOUT", None), ("v2-foreign", "TIMEOUT", None),
                ("v2-conflict", "INVALID_EVIDENCE", None)]:
            with self.subTest(mode=mode):
                self.configure(mode)
                run = self.run_attempt()
                result = json.loads(run.stdout)["result"]
                self.assertEqual((result["status"], result["startingSeat"]), (status, start))
                if status != "NORMAL":
                    self.assertIsNone(result["winnerSeat"])
                    self.assertIsNone(result["outcome"])

    def test_pinned_printings_follow_decks_through_rotation_and_block_changed_art(self):
        key = "0/2/candidate"
        for mode, expected, released in (("pinned", "NORMAL", True),
                                         ("pinned-other-art", "INVALID_EVIDENCE", False),
                                         ("pinned-after-release", "INVALID_EVIDENCE", True),
                                         ("pinned-skip-release", "INVALID_EVIDENCE", False),
                                         ("pinned-timeout", "TIMEOUT", True),
                                         ("v2-normal", "INVALID_EVIDENCE", False)):
            with self.subTest(mode=mode):
                self.configure(mode)
                path = self.work / "config.json"
                cfg = json.loads(path.read_text())
                cfg.update(version="COMMANDER_DEV_EXECUTION_V2", gameSeconds=.4)
                for entry in cfg["deckFiles"].values():
                    card = Path(entry["path"]).name
                    entry["printingsDigest"] = digest({"Commander": [
                        {"request": card + "|M10|[1]", "artIndex": 1, "count": 1}]})
                path.write_text(json.dumps(cfg))
                self.plan["executionConfigDigest"] = digest(cfg)
                (self.work / "plan.json").write_text(json.dumps(self.plan))
                run = self.run_attempt(key)
                self.assertEqual(run.returncode, 0 if expected == "NORMAL" else 1, run.stderr)
                attempt = json.loads(run.stdout)
                self.assertEqual(attempt["result"]["status"], expected)
                self.assertEqual((self.work / "runs" / digest(self.plan) / key / "go").exists(), released)
                self.assertEqual(attempt["process"]["launchToGameSeconds"] is not None, released)
                if mode in ("pinned", "pinned-timeout"):
                    costs = summarize(self.plan, self.work / "runs")["arms"]["candidate"]["byHostView"][0]
                    self.assertGreater(costs["slotPreparationSeconds"]["median"], 0)
                    self.assertGreater(costs["supervisorCleanupSeconds"]["median"], 0)
                    if mode == "pinned":
                        self.assertEqual(costs["nativeMatchSeconds"]["median"], .02)
                    else:
                        self.assertIsNone(costs["nativeMatchSeconds"]["median"])
                if expected == "INVALID_EVIDENCE":
                    self.assertIsNone(attempt["result"]["winnerSeat"])
                    self.assertIn("release" if mode == "pinned-skip-release" else "printings", attempt["error"])
                else:
                    self.assertEqual(attempt["result"]["startingSeat"], 1)

    def test_crash_recovery_only_credits_a_first_turn_after_release(self):
        self.configure("v2-normal")
        key = "0/0/candidate"
        completed = self.run_attempt(key)
        self.assertEqual(completed.returncode, 0, completed.stderr)
        plan_id = digest(self.plan)
        original = self.work / "runs" / plan_id / key
        for released in (False, True):
            with self.subTest(released=released):
                # Reconstruct an interrupted attempt with a complete first turn
                # and no receipt. Only the parent can attest to release.
                root = self.work / str(released)
                work = root / plan_id / key
                work.mkdir(parents=True)
                (root / "active").write_text(json.dumps(dict(
                    version="COMMANDER_SERVICE_MARKER_V1", planDigest=plan_id, slot=key, serviceScope={})))
                for name in ("plan.json", "config.json"):
                    shutil.copy(self.work / name, root / plan_id)
                assignment = json.loads((original / "assignment.json").read_text())
                assignment["serviceScope"] = {}
                assignment["command"] = [arg.replace(str(self.work / "runs"), str(root))
                                         for arg in assignment["command"]]
                (work / "assignment.json").write_text(json.dumps(assignment))
                shutil.copy(original / "child.jsonl", work)
                if released:
                    shutil.copy(original / "go", work)
                with patch("run_slot.verify_empty"):
                    assignment_path = work / "assignment.json"
                    assignment_path.unlink()
                    with self.assertRaisesRegex(ValueError, "missing assignment"):
                        recover_slot(self.plan, key, root)
                    self.assertTrue((root / "active").exists())
                    self.assertFalse((work / "attempt.json").exists())
                    assignment_path.write_text(json.dumps(assignment))
                    with patch("run_slot.Path.unlink", autospec=True, side_effect=self.interrupt_at_release(
                            error=OSError("interrupted recovery"))), self.assertRaisesRegex(OSError, "interrupted recovery"):
                        recover_slot(self.plan, key, root)
                    receipt = work / "attempt.json"
                    published = receipt.read_bytes()
                    self.assertTrue((root / "active").exists())
                    result = recover_slot(self.plan, key, root)["result"]
                    self.assertEqual(receipt.read_bytes(), published)
                    self.assertFalse((root / "active").exists())
                self.assertEqual(result["status"], "SUPERVISOR_FAILURE")
                self.assertEqual(result["startingSeat"], 1 if released else None)
                self.assertIsNone(result["winnerSeat"])

    def test_actual_supervisor_loss_quarantines_slot_until_external_owner_reaps(self):
        self.configure("v2-service-loss")
        runner = Path(__file__).with_name("run_slot.py").resolve()
        # Run the kill probe under the production Linux subreaper so even an
        # assertion failure cannot leave the orphaned game process behind.
        driver = """
from pathlib import Path
import subprocess, sys, time
argv = [sys.executable, sys.argv[1], 'plan.json', 'config.json']
owner = subprocess.Popen([*argv, '0/0/candidate', 'runs'])
try:
    limit = time.monotonic() + 5
    while not list(Path('runs').glob('*/0/0/candidate/detached')):
        if owner.poll() is not None or time.monotonic() >= limit:
            raise RuntimeError('first game did not enter gameplay')
        time.sleep(.01)
finally:
    owner.kill()
    owner.wait()
retry = subprocess.run([*argv, '0/0/control', 'runs'], capture_output=True)
if retry.returncode != 2 or not Path('runs/active').is_file():
    raise RuntimeError('unresolved supervisor loss admitted another game')
"""
        outer = subprocess.run([sys.executable, str(runner.with_name("process_boundary.py")),
                                "--wall-seconds", "9", "--cleanup-seconds", "3", "--",
                                sys.executable, "-c", driver, str(runner)],
                               cwd=self.work, capture_output=True, text=True, timeout=15, check=True)
        proof = json.loads(outer.stdout)
        self.assertEqual(proof["exitCode"], 0, outer.stderr)
        self.assertFalse(proof["wallTimeout"])
        self.assertEqual(proof["descendantsReaped"], 2)
        base = self.work / "runs" / digest(self.plan)
        self.assertTrue((base / "0/0/candidate/assignment.json").exists())
        self.assertFalse((base / "0/0/candidate/attempt.json").exists())
        self.assertFalse((base / "0/0/control").exists())

    def test_restart_checks_kernel_scope_and_preserves_an_already_published_receipt(self):
        self.configure("normal")
        group = self.work / "groups" / "forge-benchmark-unit.service"
        group.mkdir(parents=True)
        events = group / "cgroup.events"
        info = group.stat()
        scope = {"unit": group.name, "group": "/" + group.name, "host": host_identity(),
                 "inode": info.st_ino, "parentInode": group.parent.stat().st_ino, "device": info.st_dev}
        runs = self.work / "runs"
        slot = "0/0/candidate"
        base = runs / digest(self.plan) / slot
        # Use the actual slot launcher and publisher, then reproduce death in the
        # interval after the final link but before removing its admission marker.
        pid = os.fork()
        if pid == 0:
            try:
                with patch("run_slot.identify_service", return_value=scope), patch("run_slot.Path.unlink",
                        autospec=True, side_effect=self.interrupt_at_release()):
                    run_slot(self.plan, json.loads((self.work / "config.json").read_text()), slot, runs, group.name)
            finally:
                os._exit(2)
        self.assertEqual(os.waitstatus_to_exitcode(os.waitpid(pid, 0)[1]), -signal.SIGKILL)
        original = (base / "attempt.json").read_bytes()
        with patch("service_scope.CGROUP", group.parent):
            with exclusive_root(runs), self.assertRaises(BlockingIOError):
                recover_slot(self.plan, slot, runs)
            events.write_text("populated 1\n")
            with self.assertRaisesRegex(ValueError, "still owns"):
                recover_slot(self.plan, slot, runs)
            self.assertTrue((runs / "active").exists())
            events.write_text("populated 0\n")
            # Correctly shaped evidence can still contradict the actual game.
            for path, change in (
                    (base / "attempt.json", lambda row: row["result"].update(winnerSeat=3)),
                    (base / "attempt.json", lambda row: row["process"].update(exitCode=1)),
                    (base / "assignment.json", lambda row: row["command"].append("other-deck")),
                    (runs / digest(self.plan) / "config.json", lambda row: row.update(gameSeconds=120))):
                with self.subTest(file=path.name):
                    saved = path.read_bytes()
                    altered = json.loads(saved)
                    change(altered)
                    path.write_text(json.dumps(altered))
                    try:
                        with self.assertRaises(ValueError):
                            recover_slot(self.plan, slot, runs)
                        self.assertTrue((runs / "active").exists())
                        self.assertEqual(json.loads(path.read_bytes()), altered)
                    finally:
                        path.write_bytes(saved)
            self.assertEqual(recover_slot(self.plan, slot, runs)["result"]["status"], "NORMAL")
        self.assertEqual((base / "attempt.json").read_bytes(), original)
        self.assertFalse((runs / "active").exists())
        self.assertEqual(self.run_attempt("0/0/control").returncode, 0)

    def test_interrupted_reservation_is_counted_once_even_before_child_launch(self):
        self.configure("normal")
        runs = self.work / "runs"
        group = self.work / "groups" / "forge-benchmark-reservation.service"
        group.mkdir(parents=True)
        scope = {"group": "/" + group.name, "unit": group.name, "host": host_identity(),
                 "parentInode": group.parent.stat().st_ino, "device": group.stat().st_dev,
                 "inode": group.stat().st_ino}
        key = "0/0/candidate"
        with patch("run_slot.identify_service", return_value=scope), patch("run_slot.snapshot_classpath",
                side_effect=OSError("interrupted staging")), self.assertRaisesRegex(OSError, "staging"):
            run_slot(self.plan, json.loads((self.work / "config.json").read_text()), key, runs, group.name)
        self.assertTrue((runs / "active").exists())
        with patch("service_scope.CGROUP", group.parent):
            with self.assertRaisesRegex(ValueError, "different attempt"):
                recover_slot(self.plan, "0/0/control", runs)
            group.rmdir()
            result = recover_slot(self.plan, key, runs)["result"]
            self.assertEqual((result["status"], result["winnerSeat"]), ("SUPERVISOR_FAILURE", None))
        self.assertEqual(collect_attempts(self.plan, runs)["attempts"], [result])
        self.assertEqual(self.run_attempt().returncode, 2)

    @staticmethod
    def interrupt_at_release(error=None):
        unlink = Path.unlink
        def interrupt(path, *args, **kwargs):
            if path.name == "active":
                if error is not None:
                    raise error
                os.kill(os.getpid(), signal.SIGKILL)
            return unlink(path, *args, **kwargs)
        return interrupt

    def test_service_check_refuses_to_pass_a_host_without_manager_tools(self):
        # A successful unittest invocation can include a skipped service test.
        # The qualification command must expose that as a nonzero refusal.
        command = Path(__file__).with_name("qualify_service.py")
        for options, expected in (([], "COMMANDER_SERVICE_CHECK_V1"),
                                  (["--campaign"], "COMMANDER_CAMPAIGN_SERVICE_CHECK_V1")):
            with self.subTest(options=options):
                job = subprocess.run([sys.executable, "-B", str(command), *options], cwd=self.work, timeout=10,
                                     env={**os.environ, "PATH": str(self.work)}, text=True, capture_output=True)
                self.assertEqual(job.returncode, 2, job.stderr)
                proof = json.loads(job.stdout)
                self.assertEqual(proof["version"], expected)
                self.assertEqual(proof["status"], "BLOCKED")
                self.assertIn("systemd-run", proof["reason"])
                self.assertNotIn("checks", proof)
                self.assertFalse((self.work / "runs").exists())

    def test_real_service_manager_cleans_detached_game_and_restart_publishes_unknown(self):
        self.exercise_service_loss(managed=False)

    def test_real_campaign_service_recovers_and_advances_once_in_fresh_unit(self):
        self.exercise_service_loss(managed=True)

    def exercise_service_loss(self, *, managed):
        if not shutil.which("systemd-run") or not shutil.which("systemctl"):
            self.skipTest("requires systemd-run and systemctl")
        manager = subprocess.run(["systemctl", "--user", "show", "--property=Version"],
                                 capture_output=True, text=True, timeout=10)
        if manager.returncode or not manager.stdout.strip().startswith("Version="):
            self.skipTest("requires a Linux systemd user manager")
        if not Path("/sys/fs/cgroup/cgroup.controllers").is_file():
            self.skipTest("requires the unified cgroup v2 hierarchy")
        if not hasattr(os, "pidfd_open"):
            self.skipTest("requires Linux pidfd support to verify detached child exit")
        self.manager_version = manager.stdout.strip().removeprefix("Version=")
        self.configure("v2-service-loss")
        unit = f"forge-benchmark-{uuid.uuid4().hex}.service"
        runner = Path(__file__).with_name("campaign.py" if managed else "run_slot.py").resolve()
        key = "0/0/candidate"
        runs = self.work / "runs"
        work = runs / digest(self.plan) / key
        args = [sys.executable, "-B", str(runner), "plan.json", "config.json"]
        args.extend(["runs", "--alpha", ".05", "--max-games", "1"] if managed else [key, "runs"])

        def service_command(name):
            self.addCleanup(subprocess.run, ["systemctl", "--user", "stop", name],
                            capture_output=True, timeout=15)
            return ["systemd-run", "--user", "--service-type=exec", "--unit", name,
                    "--working-directory", str(self.work), "--property=KillMode=control-group",
                    "--", *args, "--service-unit", name]

        subprocess.run(service_command(unit), check=True, timeout=15, stdout=sys.stderr)
        deadline = time.monotonic() + 15
        while not (work / "detached").exists() and time.monotonic() < deadline:
            time.sleep(.02)
        self.assertTrue((work / "detached").is_file(), "service did not reach detached gameplay")
        pid = int((work / "detached").read_text())
        descriptor = os.pidfd_open(pid)
        self.addCleanup(os.close, descriptor)
        exited = select.poll()
        exited.register(descriptor, select.POLLIN)
        scope = json.loads((runs / "active").read_bytes())["serviceScope"]
        self.assertEqual(scope["unit"], unit)
        self.assertEqual(os.getsid(pid), pid)
        self.assertIn("0::" + scope["group"], Path(f"/proc/{pid}/cgroup").read_text().splitlines())
        self.assertEqual(self.run_attempt("0/0/control").returncode, 2)
        self.assertFalse((work.parent / "control").exists())
        self.assertFalse(exited.poll(0), "detached child exited before supervisor loss")
        subprocess.run(["systemctl", "--user", "kill", "--kill-who=main", "--signal=KILL", unit],
                       check=True, timeout=10)
        deadline = time.monotonic() + 15
        if managed:
            while True:
                try:
                    verify_empty(scope)
                    break
                except (OSError, ValueError):
                    if time.monotonic() >= deadline:
                        raise
                    time.sleep(.05)
            self.assertTrue(exited.poll(0), "detached child survived service cleanup")
            self.assertTrue((runs / "active").is_file())
            self.assertFalse((work / "attempt.json").exists())
            second = f"forge-benchmark-{uuid.uuid4().hex}.service"
            command = service_command(second)
            command[1:1] = ["--wait", "--pipe"]
            restarted = subprocess.run(command, capture_output=True, text=True, timeout=30)
            self.assertEqual(restarted.returncode, 0, restarted.stderr)
            recovered, continued, summary = map(json.loads, restarted.stdout.splitlines())
            result = recovered["recovered"]
            self.assertEqual((summary["attempted"], summary["newAttempts"], summary["nextSlot"]),
                             (2, 1, "0/1/control"))
            self.assertEqual(continued["id"], "0/0/control")
            self.assertEqual(continued["status"], "NORMAL")
            self.assertEqual(len(list((runs / "receipts").glob("*.json"))), 2)
            control_assignment = json.loads((work.parent / "control/assignment.json").read_bytes())
            self.assertEqual(control_assignment["serviceScope"]["unit"], second)
        else:
            while True:
                recovered = subprocess.run([*args, "--recover"], cwd=self.work, capture_output=True,
                                           text=True, timeout=10)
                if recovered.returncode != 2 or time.monotonic() >= deadline:
                    break
                time.sleep(.05)
            self.assertEqual(recovered.returncode, 1, recovered.stderr)
            self.assertTrue(exited.poll(0), "recovery unlocked while the detached child was still running")
            result = json.loads(recovered.stdout)["result"]
        self.assertEqual((result["status"], result["startingSeat"], result["winnerSeat"], result["outcome"]),
                         ("SUPERVISOR_FAILURE", 1, None, None))
        self.assertFalse((runs / "active").exists())
        original = (work / "attempt.json").read_bytes()
        self.assertEqual(json.loads(original)["result"], result)
        if managed:
            self.assertEqual(collect_attempts(self.plan, runs)["attempts"], [result, continued])
            return
        self.assertEqual(json.loads(original), json.loads(recovered.stdout))
        self.assertEqual(self.run_attempt().returncode, 2)
        # Continue under the exact same config and digest. Only the candidate
        # creates a detached process. The control should complete normally.
        control = self.run_attempt("0/0/control")
        self.assertEqual(control.returncode, 0, control.stderr)
        self.assertEqual((work / "attempt.json").read_bytes(), original)
        continued = json.loads(control.stdout)["result"]
        self.assertEqual((continued["id"], continued["status"]), ("0/0/control", "NORMAL"))
        self.assertEqual(collect_attempts(self.plan, runs)["attempts"], [result, continued])
