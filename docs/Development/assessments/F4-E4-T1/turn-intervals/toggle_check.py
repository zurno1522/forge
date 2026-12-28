"""ST73x. Validate the fixed builds and the on/off/on sequence before comparing costs."""
from hashlib import sha256
from pathlib import Path
import sys

import enumeration_cost
from turn_cost import SINGLE, action_sequence, read_closed
import wait_cost


def build_hash(root, vm):
    build = "toggle" if vm.startswith("toggle") else "waits"
    classes = root / build
    files = sorted(classes.rglob("*.class"))
    expected = {f.relative_to(classes).as_posix(): sha256(f.read_bytes()).hexdigest() for f in files}
    manifest = root / vm / "classes.sha256"
    rows = read_closed(manifest)
    entries = {name: digest for digest, name in (line.split("  ./") for line in rows)}
    if (entries != expected or len(entries) != len(rows)
            or not {"forge/view/TurnCapture.class", "forge/ai/AiController.class",
                    "forge/view/WaitCapture.class", "forge/view/TurnFixture.class"} <= entries.keys()
            or ("forge/view/EnumerationCapture.class" in entries) != (build == "toggle")):
        raise ValueError("unexpected build or changed class manifest")
    return sha256(manifest.read_bytes()).hexdigest()


def evidence(folder, enabled):
    if (folder / "enumeration.txt").exists() != enabled:
        raise ValueError("wrong enumeration mode")
    if enabled:
        return enumeration_cost.review(folder)
    return dict(waits=wait_cost.review(folder), enumeration=None)


def smoke(root):
    reference = None
    shape = None
    for vm in ("toggleSmoke", "waitsSmoke"):
        build_hash(root, vm)
        for position in ("first", "off", "last"):
            folder = root / vm / position
            enabled = vm == "toggleSmoke" and position != "off"
            row = evidence(folder, enabled)
            waits = row["waits"]
            behavior = (read_closed(folder / "outcome.txt"), waits["evaluationsPerCall"],
                        waits["workerOutcomes"], waits["getOutcomes"])
            if reference is None:
                reference = behavior
            if (behavior != reference or action_sequence(folder) != action_sequence(SINGLE)
                    or waits["evaluationsPerCall"] != {0: 39, 1: 11}
                    or waits["workerOutcomes"] != {"returned": 11} or waits["getOutcomes"] != {"RETURNED": 11}):
                raise ValueError("different behavior or missing waits")
            if enabled:
                current = row["enumeration"]["shapeSha256"]
                if shape is not None and shape != current:
                    raise ValueError("enumeration changed after reactivation")
                shape = current
    return shape


if __name__ == "__main__":
    print(smoke(Path(sys.argv[1])))
