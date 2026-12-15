"""Content-addressed JVM classpath for development attempts."""
import hashlib
import os
from pathlib import Path
import shutil
import tempfile


def file_hash(path):
    with path.open("rb") as stream:
        return hashlib.file_digest(stream, "sha256").hexdigest()


def snapshot_classpath(jars, root):
    # A Maven compile can remove a class during a game. Run solely from the
    # verified attempt runtime, even if the original files change afterwards.
    root.mkdir(exist_ok=True)
    paths = []
    for jar in jars:
        dest = root / (jar["sha256"] + ".jar")
        if not dest.exists():
            with tempfile.NamedTemporaryFile(dir=root, delete=False) as target:
                pending = Path(target.name)
                try:
                    with Path(jar["path"]).open("rb") as source:
                        shutil.copyfileobj(source, target)
                    target.flush()
                    if file_hash(pending) != jar["sha256"]:
                        raise ValueError(f"classpath input changed: {jar['path']}")
                    pending.chmod(0o444)
                    os.link(pending, dest)
                finally:
                    pending.unlink()
        elif file_hash(dest) != jar["sha256"]:
            raise ValueError(f"frozen runtime changed: {dest}")
        paths.append(str(dest))
    return os.pathsep.join(paths)
