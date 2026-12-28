from pathlib import Path
import tempfile
import unittest
from zipfile import ZipFile

from review_pair import check_module


class ModuleReview(unittest.TestCase):
    def setUp(self):
        tmp = tempfile.TemporaryDirectory()
        self.addCleanup(tmp.cleanup)
        self.root = Path(tmp.name)
        self.name = "forge/game/phase/PhaseHandler.class"
        self.jar = {self.name: b"original", "META-INF/MANIFEST.MF": b"unchanged"}
        self.write_jar("original", self.jar)
        for directory, data in (("stock", b"original"), ("marked", b"instrumented")):
            path = self.root / directory / self.name
            path.parent.mkdir(parents=True)
            path.write_bytes(data)

    def write_jar(self, name, files):
        with ZipFile(self.root / name, "w") as jar:
            for key, value in files.items():
                jar.writestr(key, value)

    def review(self, **changes):
        self.write_jar("capture", {**self.jar, self.name: b"instrumented", **changes})
        return check_module(self.root / "original", self.root / "capture",
                            self.root / "stock", self.root / "marked", "forge/game")

    def test_only_exact_recompiled_probe_can_replace_the_original(self):
        self.assertEqual(self.review(), [self.name])
        for entry in (self.name, "META-INF/MANIFEST.MF", "forge/game/Other.class"):
            with self.subTest(entry=entry), self.assertRaisesRegex(ValueError, "unexpected"):
                self.review(**{entry: b"unrelated"})

    def test_stale_reference_rejected_even_if_capture_matches_its_build(self):
        (self.root / "stock" / self.name).write_bytes(b"different compiler output")
        with self.assertRaisesRegex(ValueError, "original bytecode"):
            self.review()
