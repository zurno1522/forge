"""Load and verify MAIN2 VALUE_STATE_V1/V2 snapshots joined strictly against parent receipts (F5-E3-T1/T3)."""
import hashlib
import json
from pathlib import Path

from schema import FEATURES_BY_CONTRACT, NUM_SEATS, load_json, unique_fields


def block_split(block_id, val_fraction=0.20, salt="VALUE_PILOT_V1"):
    """Deterministic block-level train/val assignment so shared-seed blocks never leak across splits."""
    if not 0.0 < val_fraction < 1.0:
        raise ValueError("val_fraction must be strictly between 0 and 1")
    digest = hashlib.sha256(f"{salt}:{block_id}".encode("utf-8")).digest()
    unit = int.from_bytes(digest[:8], "big") / float(1 << 64)
    return "val" if unit < val_fraction else "train"


def seat_deck_labels(slot_dir):
    """Read commander deck labels by seat (1..4) from child.jsonl's ASSIGNED header if present."""
    child_path = Path(slot_dir) / "child.jsonl"
    if not child_path.is_file():
        return {}
    with child_path.open(encoding="utf-8") as stream:
        first_line = stream.readline().strip()
    if not first_line:
        return {}
    assigned = json.loads(first_line)
    labels = {}
    for part in assigned.get("participants", ()):
        seat = part.get("seat")
        deck = part.get("deck", {})
        cmd_entries = deck.get("Commander") if isinstance(deck, dict) else None
        if isinstance(cmd_entries, list) and cmd_entries:
            name = " + ".join(str(c["name"]) for c in cmd_entries if isinstance(c, dict) and "name" in c)
        else:
            name = (deck.get("name") if isinstance(deck, dict) else None) or f"seat-{seat}"
        if seat is not None:
            labels[int(seat)] = str(name)
    return labels


def load_verified_snapshots(run_dirs, *, arms="all", observer="all"):
    """
    Collect eligible VALUE_STATE_V1 or VALUE_STATE_V2 rows from one or more campaign/run directories.

    Only slots whose immutable parent `attempt.json` has status=="NORMAL" and outcome=="WIN"
    with a valid single winnerSeat (1..4) are admitted. Timeouts, errors, draws, and unverified
    directories are strictly excluded. All admitted snapshots must share one feature contract.

    When observer=="focal", only rows recorded from the slot's focal seat (rotation + 1 in
    COMMANDER_SCHEDULE_V1) are kept, eliminating cross-deck confounding in asymmetric pods.
    """
    if arms not in ("all", "candidate", "control"):
        raise ValueError("arms must be 'all', 'candidate', or 'control'")
    if observer not in ("all", "focal"):
        raise ValueError("observer must be 'all' or 'focal'")
    rows = []
    detected_contract = None
    stats = {"contract": None, "admitted_games": 0, "skipped_non_normal": 0, "skipped_draws": 0,
             "skipped_missing_snapshots": 0, "skipped_arm_filter": 0,
             "skipped_non_focal_rows": 0, "rows": 0}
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
            try:
                rotation = int(parts[1])
            except ValueError as err:
                raise ValueError(f"malformed rotation in slot id {slot_id}: {attempt_path}") from err
            if not 0 <= rotation < NUM_SEATS:
                raise ValueError(f"rotation out of range in slot id {slot_id}: {attempt_path}")
            focal_seat = rotation + 1
            block_id = f"{plan_digest}:{parts[0]}"
            game_id = f"{plan_digest}:{slot_id}"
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
            deck_labels = seat_deck_labels(attempt_path.parent)
            stats["admitted_games"] += 1
            with snap_path.open(encoding="utf-8") as stream:
                for line_no, raw in enumerate(stream, 1):
                    if not raw.strip():
                        continue
                    rec = json.loads(raw, object_pairs_hook=unique_fields)
                    rec_ver = rec.get("version")
                    if rec_ver not in FEATURES_BY_CONTRACT:
                        raise ValueError(f"unsupported snapshot contract {rec_ver} at {snap_path}:{line_no}")
                    if detected_contract is None:
                        detected_contract = rec_ver
                        stats["contract"] = detected_contract
                    elif rec_ver != detected_contract:
                        raise ValueError(
                            f"mixed snapshot contracts ({detected_contract} vs {rec_ver}) at {snap_path}:{line_no}"
                        )
                    if rec.get("planDigest") != plan_digest or rec.get("slot") != slot_id:
                        raise ValueError(f"snapshot provenance mismatch at {snap_path}:{line_no}")
                    feats = rec.get("features")
                    rel = rec.get("relativeSeats")
                    expected_len = len(FEATURES_BY_CONTRACT[detected_contract])
                    if (not isinstance(feats, list) or len(feats) != expected_len
                            or not isinstance(rel, list) or len(rel) != NUM_SEATS
                            or sorted(rel) != [1, 2, 3, 4]):
                        raise ValueError(f"invalid snapshot payload at {snap_path}:{line_no}")
                    obs_seat = rec.get("observerSeat")
                    if observer == "focal" and obs_seat != focal_seat:
                        stats["skipped_non_focal_rows"] += 1
                        continue
                    target = rel.index(winner_seat)
                    rows.append({
                        "contract": detected_contract,
                        "block_id": block_id,
                        "game_id": game_id,
                        "plan_digest": plan_digest,
                        "slot": slot_id,
                        "arm": arm,
                        "turn": rec["turn"],
                        "focal_seat": focal_seat,
                        "observer_seat": obs_seat,
                        "deck": deck_labels.get(obs_seat, f"seat-{obs_seat}"),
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
