"""Per-seat interval checks for the opt-in original MAIN worker diagnostic."""
from collections import Counter

NORMAL = ("exhausted", "exactCap", "earlyCap")
CENSORED = ("expired", "timedOut", "interrupted", "error")
TERMINALS = (*NORMAL, *CENSORED, "empty")
FIELDS = {"entries", *TERMINALS, "unvisited", "unknownCapacity", "belowWidth", "extrasSpace", "both"}


class ScanIntervals:
    def __init__(self, discovery):
        self.discovery = discovery
        self.totals = {seat: Counter() for seat in range(1, 5)}

    def record(self, row, policy, priority_calls):
        if self.discovery is None:
            raise ValueError("missing registered MAIN scan profile")
        data = row["mainScans"]
        accumulate(self.totals[row["seat"]], data, policy, priority_calls)
        reconcile(data, self.discovery, row["availability"])

    def by_seat(self):
        return {seat: summarize(counts) for seat, counts in self.totals.items()}


def enabled(properties):
    flag = properties.get("FLAT_MC_DISCOVERY")
    extra = properties.get("FLAT_MC_EXTRA_CANDIDATES")
    if not isinstance(flag, str) or not isinstance(extra, str):
        raise ValueError("missing MAIN scan profile")
    return flag.lower() == "true" and int(extra) > 0


def reconcile(data, discovery, availability):
    # Land and spell searches share picker mode MAIN. Only the spell route collects this list.
    required = sum(row["route"] == "MAIN" for row in availability["returns"])
    required += availability["prioritySkips"].get("MAIN_SINGLE", 0)
    entries = data.get("entries", 0)
    if discovery and entries - data.get("empty", 0) < required:
        raise ValueError("missing MAIN scan for spell route")
    if not discovery and entries:
        raise ValueError("MAIN scan without discovery")


def accumulate(totals, data, policy, priority_calls):
    # The producer drains only completed intervals. Missing trailing lines stay outside the denominator.
    if (not isinstance(data, dict) or data.keys() - FIELDS
            or any(type(n) is not int or not 0 < n < 2**63 for n in data.values())):
        raise ValueError("invalid MAIN scan counters")
    c = Counter(data)
    if (c["entries"] != sum(c[k] for k in TERMINALS) or c["entries"] > priority_calls
            or (policy != "M" and c["entries"])):
        raise ValueError("MAIN scans disagree with worker outcomes or seat activity")
    early = c["earlyCap"]
    if not early <= c["unvisited"] <= early * (2**31 - 1):
        raise ValueError("MAIN scan unvisited count contradicts early stops")
    both = c["both"]
    union = c["belowWidth"] + c["extrasSpace"] - both
    if both > min(c["belowWidth"], c["extrasSpace"]) or union + c["unknownCapacity"] > early:
        raise ValueError("inconsistent MAIN scan capacity overlap")
    totals.update(c)


def summarize(totals):
    complete = sum(totals[k] for k in NORMAL)
    early = totals["earlyCap"]
    known = early - totals["unknownCapacity"]
    return dict(counts={k: totals[k] for k in sorted(FIELDS)}, completedNonempty=complete,
                censored=sum(totals[k] for k in CENSORED),
                earlyStopFraction=early / complete if complete else None,
                capacityObserved=known,
                capacityFractions={k: totals[k] / known if known else None
                                   for k in ("belowWidth", "extrasSpace", "both")})
