import json
from pathlib import Path
import subprocess
import sys
import tempfile
import unittest

from report import analyze, collect_attempts
from runtime_inputs import file_hash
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
    if mode == 'v2-foreign':
        assigned['id'] = 'foreign'
    print(json.dumps(assigned), file=stream, flush=True)
    path.with_name('ready').touch()
    while not path.with_name('go').exists():
        time.sleep(.005)
    row = dict(kind='OUTCOME', outcome='WIN', winnerSeat=2, startingSeat=1, activity=activity)
    if mode.startswith('v2') and mode != 'v2-before-turn':
        print(json.dumps(dict(kind='FIRST_TURN', startingSeat=2 if mode=='v2-conflict' else 1)), file=stream, flush=True)
    if mode == 'wait-for-owner':
        path.with_name('in-game').touch()
        time.sleep(12)
    if mode in ('v2-timeout', 'v2-foreign', 'v2-before-turn'):
        stream.write('{"partial":')
        stream.flush()
        time.sleep(5)
    if mode == 'wrong-seat':
        activity[1]['search'].update(started=1, returned=1, returnedReasons={'test':1})
    print(json.dumps(row), file=stream)
sys.exit(86 if mode == 'abandon' else 0)
"""


@unittest.skipUnless(sys.platform == "linux", "Linux child supervision")
class SlotTest(unittest.TestCase):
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
        cfg = {"version": "COMMANDER_DEV_EXECUTION_V1", "javaCommand": [sys.executable, "-c", PEER, mode],
               "classPath": [{"path": str(self.jar), "sha256": file_hash(self.jar)}],
               "workingDirectory": str(self.work), "wallSeconds": 6, "gameSeconds": .2 if mode.startswith("v2") else 3, "cleanupSeconds": 2,
               "propertiesDigest": digest({"test": "value"}), "buildFiles": [next(iter(self.files.values()))],
               "deckFiles": self.files}
        self.plan["executionConfigDigest"] = digest(cfg)
        (self.work / "config.json").write_text(json.dumps(cfg))
        (self.work / "plan.json").write_text(json.dumps(self.plan))

    def run_attempt(self, key="0/0/candidate"):
        return subprocess.run([sys.executable, str(Path(__file__).with_name("run_slot.py")), "plan.json",
                               "config.json", key, "runs"], cwd=self.work, capture_output=True, text=True, timeout=12)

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

    def test_actual_supervisor_loss_quarantines_slot_until_external_owner_reaps(self):
        self.configure("wait-for-owner")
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
    while not list(Path('runs').glob('*/0/0/candidate/in-game')):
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
        self.assertEqual(proof["descendantsReaped"], 1)
        base = self.work / "runs" / digest(self.plan)
        self.assertTrue((base / "0/0/candidate/assignment.json").exists())
        self.assertFalse((base / "0/0/candidate/attempt.json").exists())
        self.assertFalse((base / "0/0/control").exists())
