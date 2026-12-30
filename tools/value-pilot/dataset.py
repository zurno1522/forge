"""Load and verify MAIN2 VALUE_STATE_V1 snapshots joined strictly against parent receipts (F5-E3-T1)."""
import hashlib
import json
from pathlib import Path

from schema import CONTRACT_VERSION, FEATURE_COUNT, NUM_SEATS, load_json, unique_fields


def block_split(block_id, val_fraction=0.20, salt="VALUE_PILOT_V1"):
    """Deterministic block-level train/val assignment so shared-seed blocks never leak across splits."""
    if not 0.0 < val_fraction < 1.0:
        raise ValueError("val_fraction must be strictly between 0 and 1")
    digest = hashlib.sha256(f"{salt}:{block_id}".encode("utf-8")).digest()
    unit = int.from_bytes(digest[:8], "big") / float(1 << 64)
    return "val" if unit < val_fraction else "train"


def load_verified_snapshots(run_dirs, *, arms="all"):
    """
    Collect eligible VALUE_STATE_V1 rows from one or more campaign/run directories.

    Only slots whose immutable parent `attempt.json` has status=="NORMAL" and outcome=="WIN"
    with a valid single winnerSeat (1..4) are admitted. Timeouts, errors, draws, and unverified
    directories are strictly excluded.
    """
    if arms not in ("all", "candidate", "control"):
        raise ValueError("arms must be 'all', 'candidate', or 'control'")
    rows = []
    stats = {"admitted_games": 0, "skipped_non_normal": 0, "skipped_draws": 0,
             "skipped_missing_snapshots": 0, "skipped_arm_filter": 0, "rows": 0}
    seen_keys = set()
    for root in run_dirs:
        root_path = Path(root)
        for attempt_path in sorted(root_path.glob("*/*/*/*/attempt.json")):
            receipt = load_json(attempt_path)
            if receipt.get("version") != "COMMANDER_ATTEMPT_V1":
                raise ValueError(f"unexpected attempt receipt version: {attempt_path}")
            plan_digest = receipt["planDigest"]
            result = receipt["result"]
            slot_id = result["id"]
            parts = slot_id.split("/")
            if len(parts) != 3 or parts[2] not in ("control", "candidate"):
                raise ValueError(f"malformed slot id {slot_id} in {attempt_path}")
            block_id = f"{plan_digest}:{parts[0]}"
            arm = parts[2]
            dedupe_key = (plan_digest, slot_id)
            if dedupe_key in seen_keys:
                continue
            seen_keys.add(dedupe_key)
            if arms != "all" and arm != arms:
                stats["skipped_arm_filter"] += 1
                continue
            if result.get("status") != "NORMAL":
                stats["skipped_non_normal"] += 1
                continue
            winner_seat = result.get("winnerSeat")
            if result.get("outcome") != "WIN" or type(winner_seat) is not int or not 1 <= winner_seat <= NUM_SEATS:
                stats["skipped_draws"] += 1
                continue
            snap_path = attempt_path.with_name("value-snapshots.jsonl")
            if not snap_path.is_file():
                stats["skipped_missing_snapshots"] += 1
                continue
            stats["admitted_games"] += 1
            with snap_path.open(encoding="utf-8") as stream:
                for line_no, raw in enumerate(stream, 1):
                    if not raw.strip():
                        continue
                    rec = json.loads(raw, object_pairs_hook=unique_fields)
                    if (rec.get("version") != CONTRACT_VERSION
                            or rec.get("planDigest") != plan_digest
                            or rec.get("slot") != slot_id):
                        raise ValueError(f"snapshot provenance mismatch at {snap_path}:{line_no}")
                    feats = rec.get("features")
                    rel = rec.get("relativeSeats")
                    if (not isinstance(feats, list) or len(feats) != FEATURE_COUNT
                            or not isinstance(rel, list) or len(rel) != NUM_SEATS
                            or sorted(rel) != [1, 2, 3, 4]):
                        raise ValueError(f"invalid snapshot payload at {snap_path}:{line_no}")
                    target = rel.index(winner_seat)
                    rows.append({
                        "block_id": block_id,
                        "plan_digest": plan_digest,
                        "slot": slot_id,
                        "arm": arm,
                        "turn": rec["turn"],
                        "observer_seat": rec["observerSeat"],
                        "features": [float(v) for v in feats],
                        "target": target,
                    })
                    stats["rows"] += 1
    return rows, stats


def split_by_block(rows, *, val_fraction=0.20, salt="VALUE_PILOT_V1"):
    train_rows, val_rows = [], []
    blocks = sorted({r["block_id"] for r in rows})
    if len(blocks) < 2:
        raise ValueError("need at least 2 distinct blocks for a block-level train/val split")
    assignments = {b: block_split(b, val_fraction=val_fraction, salt=salt) for b in blocks}
    # Guarantee neither split is empty on very small block counts while staying strictly block-disjoint.
    if all(v == "train" for v in assignments.values()):
        assignments[blocks[-1]] = "val"
    elif all(v == "val" for v in assignments.values()):
        assignments[blocks[0]] = "train"
    for row in rows:
        if assignments[row["block_id"]] == "val":
            val_rows.append(row)
        else:
            train_rows.append(row)
    return train_rows, val_rows, assignments
