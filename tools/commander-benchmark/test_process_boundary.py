import json
from pathlib import Path
import subprocess
import sys
import tempfile
import unittest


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
