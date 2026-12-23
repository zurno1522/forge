"""Fixed synthetic sensitivity study for low control win rates. No Forge launches."""
import argparse
from collections import Counter
from functools import lru_cache
import json
import math
from random import Random

from study_intervals import ALPHA, SEED, TRIALS, study

BLOCK_SECONDS = 27557.898262286 / 29
SCENARIOS = (
    ("independent", False, 0, 0, 0, 0),
    ("overlap", True, 0, 0, 0, 0),
    ("partial", True, .5, 0, 0, 0),
    ("unequal", True, .5, .02, .05, 0),
    ("hiddenWins", True, .5, .02, .05, .10),
)


def masked_pair(control, candidate, missing_control, missing_candidate, hide_wins):
    """Distribution of lower/upper win differences for one fixed pair of true outcomes."""
    if candidate:
        missing_candidate += (1 - missing_candidate) * hide_wins
    result = Counter()
    for h, ph in ((control, 1 - missing_control), (None, missing_control)):
        for m, pm in ((candidate, 1 - missing_candidate), (None, missing_candidate)):
            low = (0 if m is None else m) - (1 if h is None else h)
            high = (1 if m is None else m) - (0 if h is None else h)
            if ph * pm:
                result[low, high] += ph * pm
    return result


def rotations(pair):
    """Convolve four independent pairs, keeping a rotation's endpoints together."""
    totals = {(0, 0): 1}
    for _ in range(4):
        updated = Counter()
        for (a, b), weight in totals.items():
            for (low, high), p in pair.items():
                updated[a + low, b + high] += weight * p
        totals = updated
    return {(a / 4, b / 4): p for (a, b), p in totals.items()}


def block_distribution(control, gain, overlap, shared, missing_control, missing_candidate, hide_wins):
    candidate = control + gain
    joint = {(1, 1): overlap, (1, 0): control - overlap,
             (0, 1): candidate - overlap, (0, 0): 1 - control - candidate + overlap}
    if any(not 0 <= p <= 1 for p in (*joint.values(), shared, missing_control, missing_candidate, hide_wins)):
        raise ValueError("infeasible joint outcomes or masking probabilities")
    mixed_pair, result = Counter(), Counter()
    for outcomes, weight in joint.items():
        if not weight:
            continue
        pair = masked_pair(*outcomes, missing_control, missing_candidate, hide_wins)
        for endpoints, p in pair.items():
            mixed_pair[endpoints] += weight * p
        # In the shared component the true pair repeats, while losses remain independent by game.
        if shared:
            for endpoints, p in rotations(pair).items():
                result[endpoints] += shared * weight * p
    if shared < 1:
        for endpoints, p in rotations(mixed_pair).items():
            result[endpoints] += (1 - shared) * p
    if not math.isclose(sum(result.values()), 1):
        raise ValueError("block distribution lost probability mass")
    return result


@lru_cache(maxsize=32)
def _population(**settings):
    distribution = block_distribution(**settings)
    return tuple(distribution), tuple(distribution.values())


def experiment(rng, blocks, gain, **settings):
    endpoints, weights = _population(gain=gain, **settings)
    return zip(*rng.choices(endpoints, weights=weights, k=blocks))


def review():
    rng = Random(SEED)
    rows = []
    for blocks in (636, 1272):
        for control in (.05, .10):
            for gain in (0, .05):
                for name, linked, shared, h, m, hidden in SCENARIOS:
                    overlap = control / 2 if linked else control * (control + gain)
                    row = study(rng, blocks, gain, sampler=experiment, control=control, overlap=overlap,
                                shared=shared, missing_control=h, missing_candidate=m, hide_wins=hidden)
                    rows.append(dict(row, scenario=name, workerHours=blocks * BLOCK_SECONDS / 3600))
    return dict(seed=SEED, trialsPerRow=TRIALS, alpha=ALPHA, reviews=rows)


def reliability_review():
    """Hold the outcome model fixed while varying missingness independently by arm."""
    rng = Random(SEED)
    rows = []
    for blocks in (636, 1272):
        for gain in (0, .05, .08):
            for h, m in ((0, 0), (.005, .005), (.01, .01), (.01, .02), (.02, .05)):
                row = study(rng, blocks, gain, sampler=experiment, control=.10, overlap=.05,
                            shared=.5, missing_control=h, missing_candidate=m, hide_wins=0)
                rows.append(dict(row, expectedBlockCompletion=((1 - h) * (1 - m))**4,
                                 workerHours=blocks * BLOCK_SECONDS / 3600))
    return dict(seed=SEED, trialsPerRow=TRIALS, alpha=ALPHA, reviews=rows)


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--reliability", action="store_true", help="run the separate missingness grid")
    args = parser.parse_args()
    print(json.dumps(reliability_review() if args.reliability else review(), indent=2, allow_nan=False))
