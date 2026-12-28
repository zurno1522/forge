"""Verify a disposable V11 side file only after verifying its native evidence."""
import argparse
from hashlib import sha256
import json
from pathlib import Path

from outside import load_json, outside, summarize
from verify_capture import read_closed, read_progress, reconcile


def bound_turns(folder, checked, child_hash, *, fixture=False):
    if (not checked or not checked["finalSearchVerified"] or checked["partialTailBytes"]
            or not checked["turnsObserved"]):
        raise ValueError("expected complete progress with terminal counters")
    last = checked["lastSnapshot"]
    if (last["version"] != "COMMANDER_PROGRESS_V11" or last["clockPolicy"] != "operations"
            or last["kind"] != "MATCH_END"):
        raise ValueError("expected V11 operations")
    progress = (folder / "progress.jsonl").read_bytes()
    edges = (folder / "edges.txt").read_bytes()
    binding = read_closed(folder / "edges.sha256")
    hashes = [child_hash, sha256(progress).hexdigest(), sha256(edges).hexdigest()]
    if (hashes[1] != checked["progressSha256"] or binding != [" ".join(hashes)]
            or not edges.endswith(b"\n")):
        raise ValueError("incomplete or foreign side file")
    rows = [json.loads(line) for line in progress.splitlines()]
    if any(a["priorityCalls"] for a in rows[0]["activity"]):
        raise ValueError("priority before turn one")
    result = reconcile(edges.decode("utf-8").splitlines(), rows, 32768,
                       fixture=folder if fixture else None)
    result["beforeFirstTurnNanos"] = rows[0]["elapsedNanos"]
    result["nativeMatchNanos"] = last["elapsedNanos"]
    for turn, first, end in zip(result["turns"], rows[:-1], rows[1:], strict=True):
        turn["noPicker"] = outside(first, end) is not None
        # Attack searches are disabled in the selected child. Every other
        # returned picker runs inside the original controller's priority call.
        picker_time = [0] * 4
        for row in end["activity"]:
            for call in row["pickerCalls"]:
                if call["mode"] == "ATTACK":
                    raise ValueError("unexpected attack search")
                picker_time[row["seat"] - 1] += call["turnClock"]["elapsedNanos"]
        if any(t > window for t, window in zip(picker_time, turn["priorityNanosBySeat"])):
            raise ValueError("picker time exceeds acting seat priority time")
        turn["pickerNanosBySeat"] = picker_time
    return result


def verify_fixture(folder):
    terminal = load_json(folder / "fixture")
    if terminal["kind"] != "FIXTURE_END" or terminal["startingSeat"] != 2:
        raise ValueError("unexpected fixture terminal")
    path = folder / "progress.jsonl"
    rows = [json.loads(line) for line in read_closed(path)]
    if [row["seat"] for row in rows] != [2, 3, 4, 0]:
        raise ValueError("expected two turns and the third opening")
    mixed = folder.name == "mixed"
    slot = dict(id=rows[0]["id"], policies=["H", "M" if mixed else "H", "H", "H"])
    checked = read_progress(path, "fixed", slot, 2, terminal)
    child_hash = sha256((folder / "fixture").read_bytes()).hexdigest()
    result = bound_turns(folder, checked, child_hash, fixture=True)
    if mixed and [t["noPicker"] for t in result["turns"]] != [False, True, True]:
        raise ValueError("expected search only on the first turn")
    return result


def verify_slot(root, slot):
    report = summarize(load_json(root / "plan.json"), root / "runs")
    game, = (g for g in report["games"] if g["id"] == slot)
    if game["status"] != "NORMAL":
        raise ValueError("requires verified normal completion")
    folder = root / "runs" / report["planDigest"] / slot
    child_hash = load_json(folder / "attempt.json")["childSha256"]
    result = bound_turns(folder, game["progress"], child_hash)
    return dict(result, planDigest=report["planDigest"], slot=slot)


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("directory", type=Path)
    parser.add_argument("--slot", help="verified slot ID under the supplied plan root")
    args = parser.parse_args()
    result = verify_slot(args.directory, args.slot) if args.slot else verify_fixture(args.directory)
    print(json.dumps(result, indent=2))
