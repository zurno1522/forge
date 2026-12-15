import json
import os
import signal
import time
from pathlib import Path
import subprocess
import sys
import tempfile
import unittest

from process_boundary import visible_limits


@unittest.skipUnless(sys.platform == "linux", "Linux child subreaper")
class ProcessBoundaryTest(unittest.TestCase):
    def launch(self, code, *args, wall=8):
        return subprocess.run([sys.executable, str(Path(__file__).with_name("process_boundary.py")),
                               "--wall-seconds", str(wall), "--cleanup-seconds", "4", "--",
                               sys.executable, "-c", code, *args],
                              capture_output=True, text=True, timeout=15, check=True)

    def test_natural_and_abandoned_child_exits_remain_distinct(self):
        for code in (0, 86):
            completed = self.launch(f"import sys; print('child log'); sys.exit({code})")
            evidence = json.loads(completed.stdout)
            self.assertIn("child log", completed.stderr)
            self.assertEqual(evidence["exitCode"], code)
            self.assertFalse(evidence["wallTimeout"])
            self.assertEqual(evidence["descendantsReaped"], 0)
            self.assertGreater(evidence["largestChildMaxRssKiB"], 0)
            self.assertGreater(evidence["userCpuSeconds"] + evidence["systemCpuSeconds"], 0)

    def test_service_quota_inherits_ancestor_caps_and_preserves_missing_limits(self):
        with tempfile.TemporaryDirectory() as work:
            root = Path(work)
            member = root / "membership"
            leaf = root / "slice" / "unit.service"
            leaf.mkdir(parents=True)
            (leaf / "cgroup.controllers").touch()
            (leaf / "cpu.max").write_text("max 100000\n")
            (leaf.parent / "cpu.max").write_text("200000 100000\n")
            (leaf.parent / "memory.max").write_text("max\n")
            (root / "memory.max").write_text("8589934592\n")
            member.write_text("0::/slice/unit.service\n")
            self.assertEqual(visible_limits(member, root), [
                {"cpu.max": "max 100000", "memory.max": None},
                {"cpu.max": "200000 100000", "memory.max": "max"},
                {"cpu.max": None, "memory.max": "8589934592"}])
            for entry in ("1:cpu:/slice", "0::/../hidden", "0::/missing"):
                member.write_text(entry)
                self.assertIsNone(visible_limits(member, root))

    def test_prior_helper_peak_is_never_charged_to_the_benchmark(self):
        driver = """
import json, subprocess, sys
from process_boundary import supervise
def child(mib):
    return [sys.executable, '-c', 'pages = bytearray(' + mib + ' * 1024 * 1024)']
subprocess.run(child(sys.argv[1]), check=True)
print(json.dumps(supervise(child(sys.argv[2]), 5, 2)))
"""
        for helper, game in (("1", "48"), ("48", "1")):
            run = subprocess.run([sys.executable, "-c", driver, helper, game], cwd=Path(__file__).parent,
                                 capture_output=True, text=True, timeout=10, check=True)
            process = json.loads(run.stdout)
            self.assertEqual(process["exitCode"], 0)
            if game == "48":
                self.assertGreaterEqual(process["largestChildMaxRssKiB"], 48 * 1024)
            else:
                self.assertIsNone(process["largestChildMaxRssKiB"])

    def test_detached_grandchild_is_reaped_on_both_clean_exit_and_timeout(self):
        code = """
import os, pathlib, subprocess, sys, time
detached = subprocess.Popen([sys.executable, '-c', 'import time; time.sleep(12)'], start_new_session=True)
pathlib.Path(sys.argv[1]).write_text(str(detached.pid))
time.sleep(float(sys.argv[2]))
"""
        with tempfile.TemporaryDirectory() as work:
            pidfile = Path(work) / "pid"
            for hang in (False, True):
                completed = self.launch(code, str(pidfile), "12" if hang else "0", wall=1 if hang else 8)
                evidence = json.loads(completed.stdout)
                self.assertEqual(evidence["wallTimeout"], hang)
                self.assertEqual(evidence["descendantsReaped"], 1)
                self.assertFalse(Path("/proc", pidfile.read_text()).exists())
                self.assertEqual(evidence["exitCode"], -9 if hang else 0)
                pidfile.unlink()

    def test_game_deadline_begins_at_parent_release_after_initialization(self):
        child_code = """
import pathlib, sys, time
root = pathlib.Path(sys.argv[1])
time.sleep(.3)
(root / 'ready').touch()
while not (root / 'go').exists():
    time.sleep(.005)
time.sleep(5)
"""
        driver = """
from pathlib import Path
import json, sys
from process_boundary import supervise
root = Path(sys.argv[1])
print(json.dumps(supervise([sys.executable, '-c', sys.argv[2], str(root)], 4, 2,
                           handshake=(root/'ready', root/'go', .1))))
"""
        with tempfile.TemporaryDirectory() as work:
            completed = subprocess.run([sys.executable, "-c", driver, work, child_code],
                                       cwd=Path(__file__).parent, capture_output=True, text=True,
                                       timeout=10, check=True)
            result = json.loads(completed.stdout)
            self.assertTrue(result["gameTimeout"])
            self.assertFalse(result["wallTimeout"])
            self.assertGreaterEqual(result["launchToGameSeconds"], .3)
            self.assertEqual(result["exitCode"], -9)

    def test_exit_first_observed_after_a_suspended_supervisors_deadline_stays_censored(self):
        child_code = """
import os, pathlib, sys, time
root = pathlib.Path(sys.argv[1])
(root / 'entered').write_text(str(os.getpid()))
while not (root / 'finish').exists():
    time.sleep(.005)
"""
        with tempfile.TemporaryDirectory() as work:
            root = Path(work)
            cmd = [sys.executable, str(Path(__file__).with_name("process_boundary.py")),
                   "--wall-seconds", "0.8", "--cleanup-seconds", "2", "--",
                   sys.executable, "-c", child_code, work]
            parent = subprocess.Popen(cmd, stdout=subprocess.PIPE, stderr=subprocess.PIPE, text=True)
            try:
                startup_limit = time.monotonic() + 5
                while not (root / "entered").exists():
                    if parent.poll() is not None or time.monotonic() > startup_limit:
                        self.fail("child did not enter the controlled wait")
                    time.sleep(.005)
                os.kill(parent.pid, signal.SIGSTOP)
                _, status = os.waitpid(parent.pid, os.WUNTRACED)
                self.assertTrue(os.WIFSTOPPED(status))
                time.sleep(.85)
                (root / "finish").touch()
                # Wait for the genuine child exit (zombie until the owner resumes).
                pid = int((root / "entered").read_text())
                status_file = Path("/proc", str(pid), "status")
                exit_limit = time.monotonic() + 3
                while "State:\tZ" not in status_file.read_text():
                    if time.monotonic() > exit_limit:
                        self.fail("child did not exit while its supervisor was suspended")
                    time.sleep(.005)
            finally:
                (root / "finish").touch(exist_ok=True)
                if parent.poll() is None:
                    os.kill(parent.pid, signal.SIGCONT)
                stdout, stderr = parent.communicate(timeout=5)
            self.assertEqual(parent.returncode, 0, stderr)
            proof = json.loads(stdout)
            self.assertTrue(proof["wallTimeout"])
            self.assertEqual(proof["exitCode"], 0)
