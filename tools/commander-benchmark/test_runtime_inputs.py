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

    def test_interrupted_staging_can_retry_without_trusting_partial_bytes(self):
        with tempfile.TemporaryDirectory() as work:
            root = Path(work)
            jar = root / "game.jar"
            jar.write_bytes(b"complete compiled game")
            ref = {"path": str(jar), "sha256": file_hash(jar)}
            staging = root / "staged"
            staging.mkdir()
            # Existing run roots can contain the deterministic scratch name from
            # an older killed copy. It is neither a lock nor a verified JAR.
            leftover = staging / (ref["sha256"] + ".pending")
            leftover.write_bytes(b"complete")
            frozen = Path(snapshot_classpath([ref], staging))
            self.assertEqual(frozen.read_bytes(), jar.read_bytes())
            self.assertEqual(frozen.name, ref["sha256"] + ".jar")
            self.assertEqual(leftover.read_bytes(), b"complete")
