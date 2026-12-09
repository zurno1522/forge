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
