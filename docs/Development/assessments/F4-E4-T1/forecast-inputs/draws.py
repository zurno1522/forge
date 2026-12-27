"""Reconcile debug runs with the untimed outcomes of the original declaration study."""
from collections import Counter
from pathlib import Path
import sys

from declarations import BOARDS, SEEDS, compare


def review(lines, reference):
    compare(reference)
    expected = {}
    for line in reference:
        _, policy, seed, cost, changed, target, _, draw, _ = line.split()
        if policy in ("baseline", "clear") and cost == "FREE":
            expected[policy, int(seed), changed] = target, int(draw)
    actual = {}
    for line in lines:
        head, *stacks = line.split(" | ")
        tag, policy, seed, changed, target, draw, count, tied, old, recipient = head.split()
        key = policy, int(seed), changed
        if (tag != "DRAWS" or key in actual or expected.get(key) != (target, int(draw))
                or tied not in ("OLD", "RECIPIENT") or old == recipient):
            raise ValueError(f"unexpected replay {key}")
        sites = Counter()
        for stack in stacks:
            repeats, site = stack.strip().split("x ", 1)
            if int(repeats) <= 0:
                raise ValueError("invalid draw count")
            sites[site] += int(repeats)
        if sum(sites.values()) != int(count) or not sites:
            raise ValueError(f"incomplete draw attribution {key}")
        actual[key] = sites, tied, (old, recipient)
    if actual.keys() != expected.keys():
        raise ValueError("missing replay")
    flips = Counter()
    extra = Counter()
    for changed in BOARDS:
        for seed in SEEDS:
            warm, first, ids = actual["baseline", seed, changed]
            fresh, second, paired_ids = actual["clear", seed, changed]
            if ids != paired_ids or warm - fresh:
                raise ValueError("changed defender identities or missing baseline draws")
            extra.update(fresh - warm)
            flips[changed] += first != second
    return flips, extra


if __name__ == "__main__":
    path = Path(sys.argv[1]) if len(sys.argv) > 1 else Path(__file__).with_name("draws.txt")
    ref = Path(__file__).with_name("declarations.txt")
    flips, extra = review(path.read_text().splitlines(), ref.read_text().splitlines())
    print("Tie changes by prior hand change", dict(flips))
    print("Extra calls across all pairs", dict(extra))
