from pathlib import Path
import tempfile
import unittest

from runtime_inputs import file_hash, snapshot_classpath


class ClasspathTest(unittest.TestCase):
    def test_snapshot_survives_a_rebuild_and_fresh_copy_refuses_changed_bytes(self):
        with tempfile.TemporaryDirectory() as work:
            root = Path(work)
            jar = root / "runtime.jar"
            jar.write_bytes(b"original build")
            ref = {"path": str(jar), "sha256": file_hash(jar)}
            copy = Path(snapshot_classpath([ref], root / "snapshot"))
            jar.write_bytes(b"different build")
            self.assertEqual(copy.read_bytes(), b"original build")
            with self.assertRaisesRegex(ValueError, "input changed"):
                snapshot_classpath([ref], root / "fresh")
            jar.write_bytes(b"original build")
            self.assertEqual(file_hash(Path(snapshot_classpath([ref], root / "fresh"))), ref["sha256"])
