"""Reproduce the synthetic fixed-schedule interval review. No Forge launches."""
import json
import math
from random import Random

from paired_report import paired_interval

ALPHA = .05
TRIALS = 1000
SEED = 732629


def experiment(rng, blocks, gain, *, shared=False, missing=0, hide_losses=0, hide_wins=0, rare=False, identical=False):
    """Generate four paired focal outcomes per independent block, before masking."""
    lower, upper = [], []
    for _ in range(blocks):
        low = high = 0
        for _ in range(1 if shared else 4):
            if rare:
                control, candidate = rng.random() < .005, rng.random() < .005
            else:
                # Overlap of 1/8, control-only 1/8 and candidate-only 1/8 + gain.
                u = rng.random()
                control = u < .25
                candidate = control if identical else u < .125 or .25 <= u < .375 + gain
            lost_h = missing and rng.random() < missing
            lost_m = ((missing and rng.random() < missing)
                      or (not candidate and hide_losses and rng.random() < hide_losses)
                      or (candidate and hide_wins and rng.random() < hide_wins))
            low += (0 if lost_m else candidate) - (1 if lost_h else control)
            high += (1 if lost_m else candidate) - (0 if lost_h else control)
        lower.append(low if shared else low / 4)
        upper.append(high if shared else high / 4)
    return lower, upper


def study(rng, blocks, gain, *, sampler=experiment, **settings):
    radius = math.sqrt(2 * math.log(2 / ALPHA) / blocks)
    methods = {name: dict(covers=0, aboveZero=0, aboveFivePoints=0, meanWidth=0)
               for name in ("hoeffding", "mixture")}
    for _ in range(TRIALS):
        lower, upper = sampler(rng, blocks, gain, **settings)
        original = max(-1, sum(lower) / blocks - radius), min(1, sum(upper) / blocks + radius)
        for name, (a, b) in (("hoeffding", original), ("mixture", paired_interval(lower, upper, ALPHA))):
            result = methods[name]
            result["covers"] += a <= gain <= b
            result["aboveZero"] += a > 0
            result["aboveFivePoints"] += a > .05
            result["meanWidth"] += (b - a) / TRIALS
    for row in methods.values():
        row["meanWidth"] = round(row["meanWidth"], 6)
    return dict(blocks=blocks, trueGain=gain, settings=settings, methods=methods)


if __name__ == "__main__":
    rng = Random(SEED)
    reviews = [study(rng, n, gain) for n in (327, 981, 1875) for gain in (0, .03, .05, .08)]
    for settings in (dict(shared=True), dict(missing=.01), dict(hide_losses=.10)):
        reviews.extend(study(rng, 981, gain, **settings) for gain in (0, .05))
    reviews.extend(study(rng, 981, 0, **settings) for settings in (dict(rare=True), dict(identical=True)))
    reviews.extend(study(rng, 981, gain, hide_wins=.10) for gain in (0, .05))
    print(json.dumps(dict(seed=SEED, trialsPerRow=TRIALS, alpha=ALPHA, reviews=reviews), indent=2))
