from hashlib import sha256
from pathlib import Path
import tempfile
import unittest

from toggle_check import build_hash, evidence


class ToggleChecks(unittest.TestCase):
    def test_disabled_capture_must_still_supply_the_worker_clocks(self):
        single = Path(__file__).parent / "enumeration/examples/single"
        with self.assertRaisesRegex(ValueError, "mode"):
            evidence(single, False)
        with tempfile.TemporaryDirectory() as tmp:
            folder = Path(tmp) / "single"
            folder.mkdir()
            for file in single.iterdir():
                if file.name != "enumeration.txt":
                    (folder / file.name).write_bytes(file.read_bytes())
            self.assertEqual(evidence(folder, False)["waits"], evidence(single, True)["waits"])
            with self.assertRaisesRegex(ValueError, "mode"):
                evidence(folder, True)
            waits = folder / "waits.txt"
            waits.write_bytes(waits.read_bytes()[:-1])
            with self.assertRaisesRegex(ValueError, "incomplete"):
                evidence(folder, False)

    def test_manifest_rejects_changed_classes_and_wait_only_build_used_as_toggle(self):
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            entries = []
            for name in ("ai/AiController", "view/TurnCapture", "view/WaitCapture", "view/TurnFixture"):
                path = root / "waits" / "forge" / (name + ".class")
                path.parent.mkdir(parents=True, exist_ok=True)
                path.write_bytes(name.encode())
                entries.append(f"{sha256(path.read_bytes()).hexdigest()}  ./forge/{name}.class\n")
            for vm in ("waitsA", "toggleA"):
                (root / vm).mkdir()
                (root / vm / "classes.sha256").write_text("".join(entries))
            (root / "toggle").symlink_to(root / "waits", target_is_directory=True)
            build_hash(root, "waitsA")
            with self.assertRaisesRegex(ValueError, "build"):
                build_hash(root, "toggleA")
            path.write_bytes(b"recompiled")
            with self.assertRaisesRegex(ValueError, "manifest"):
                build_hash(root, "waitsA")
