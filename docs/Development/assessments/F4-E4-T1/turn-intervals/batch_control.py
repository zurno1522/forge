"""ST74.3. Evaluate whole-block timing noise using unchanged wait-only turns."""
import json
from pathlib import Path
from statistics import mean

from enumeration_matrix import load_matrix
from reliability import checked, RUNS, SEEDS
from toggle_matrix import enabled


def batch(rows, suffix, block, clock):
    # Compare both orders within each seed. Neither turn has enumeration recording.
    pairs = []
    for seed in SEEDS:
        on = 0 if enabled("toggle" + suffix, seed, 0) else 1
        pairs.append((rows[block, seed, on][clock], rows[block, seed, 1 - on][clock]))
    noise = mean(left - right for left, right in pairs)
    injected = mean(left + 3_000_000 - right for left, right in pairs)
    return dict(controlMs=noise / 1e6, injectedMs=injected / 1e6,
                resolved=abs(noise) < 1_500_000 and injected > 1_500_000)


def report():
    base = Path(__file__).parent / "toggle"
    index = checked(load_matrix(base / "blocks.jsonl"),
                    json.loads((base / "blocks-environment.json").read_text()))
    return {clock: {f"{run}-{suffix}{block}": batch(index[run, "waits" + suffix], suffix, block, clock)
                    for run in RUNS for suffix in "AB" for block in (2, 3)}
            for clock in ("wall", "cpu")}


if __name__ == "__main__":
    print(json.dumps(report(), indent=2))
