from collections import Counter
import unittest

from candidate_scans import accumulate, enabled, reconcile, summarize


class ScanAccountingTest(unittest.TestCase):
    def test_only_nonempty_completed_scans_and_known_capacity_enter_their_respective_rates(self):
        counts = Counter()
        accumulate(counts, dict(entries=7, exhausted=1, exactCap=1, earlyCap=3, unvisited=10,
                                empty=1, interrupted=1, unknownCapacity=1, belowWidth=2, extrasSpace=1,
                                both=1), "M", 10)
        accumulate(counts, dict(entries=4, expired=1, error=1, timedOut=1, exhausted=1), "M", 4)
        row = summarize(counts)
        self.assertEqual(row["completedNonempty"], 6)
        self.assertEqual(row["censored"], 4)
        self.assertEqual(row["earlyStopFraction"], .5)
        self.assertEqual(row["capacityObserved"], 2)
        self.assertEqual(row["capacityFractions"], dict(belowWidth=1, extrasSpace=.5, both=.5))
        self.assertEqual(row["counts"]["entries"], 11)

    def test_overlap_must_fit_even_when_each_count_is_individually_possible(self):
        early = dict(entries=5, earlyCap=5, unvisited=5, belowWidth=4, extrasSpace=3)
        for both in (1, 4):
            with self.assertRaisesRegex(ValueError, "capacity overlap"):
                accumulate(Counter(), dict(early, both=both), "M", 5)

    def test_only_spell_routes_require_scans_when_discovery_is_enabled(self):
        profile = dict(FLAT_MC_DISCOVERY="true", FLAT_MC_EXTRA_CANDIDATES="3")
        activity = dict(returns=[dict(route="LAND")], prioritySkips={"LAND_SINGLE": 1})
        reconcile({}, enabled(profile), activity)
        activity["returns"].append(dict(route="MAIN"))
        with self.assertRaisesRegex(ValueError, "missing MAIN scan"):
            reconcile({}, enabled(profile), activity)
        reconcile(dict(entries=1, expired=1), enabled(profile), activity)
        for override in (dict(FLAT_MC_DISCOVERY="false"), dict(FLAT_MC_EXTRA_CANDIDATES="0")):
            discovery = enabled({**profile, **override})
            reconcile({}, discovery, activity)
            with self.assertRaisesRegex(ValueError, "without discovery"):
                reconcile(dict(entries=1, exhausted=1), discovery, activity)
