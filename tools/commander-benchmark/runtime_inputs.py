"""Content checks for the development JVM classpath and shipped rules data."""
import hashlib
import os
from pathlib import Path
import shutil
import tempfile


def file_hash(path):
    with path.open("rb") as stream:
        return hashlib.file_digest(stream, "sha256").hexdigest()


def tree_hash(root):
    """Bind every relative file name and content digest, independent of checkout location."""
    result = hashlib.sha256()

    def visit(directory):
        for path in sorted(directory.iterdir()):
            if path.is_symlink():
                raise ValueError(f"unexpected symbolic link in frozen tree: {path}")
            if path.is_dir():
                visit(path)
            elif path.is_file():
                result.update(path.relative_to(root).as_posix().encode("utf-8"))
                result.update(b"\0")
                result.update(bytes.fromhex(file_hash(path)))
            else:
                raise ValueError(f"expected regular file: {path}")

    if root.is_symlink() or not root.is_dir():
        raise ValueError(f"expected a resource directory: {root}")
    visit(root)
    return result.hexdigest()


def verify_inputs(files):
    if not files:
        raise ValueError("missing frozen input files")
    for item in files:
        path = Path(item["path"])
        kind = item.get("kind", "FILE")
        if not path.is_absolute() or kind not in ("FILE", "DIRECTORY_TREE_V1"):
            raise ValueError(f"invalid frozen input: {path}")
        actual = tree_hash(path) if kind == "DIRECTORY_TREE_V1" else file_hash(path)
        if actual != item["sha256"]:
            raise ValueError(f"frozen input differs: {path}")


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
                    try:
                        os.link(pending, dest)
                    except FileExistsError:
                        if file_hash(dest) != jar["sha256"]:
                            raise ValueError(f"frozen runtime changed: {dest}")
                finally:
                    pending.unlink()
        elif file_hash(dest) != jar["sha256"]:
            raise ValueError(f"frozen runtime changed: {dest}")
        paths.append(str(dest))
    return os.pathsep.join(paths)
