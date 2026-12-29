import unittest

from feasibility import SECOND, fits, screen


class LaterCalls(unittest.TestCase):
    def test_projection_can_reject_a_pair_even_when_replayed_endpoints_fit(self):
        pair = dict(firstScored=True, secondScored=True, projected=1200, secondEnd=900)
        self.assertFalse(fits(pair, SECOND - 1199, SECOND))
        self.assertTrue(fits(pair, SECOND - 1200, SECOND))
        self.assertFalse(fits(dict(pair, firstScored=False), 0, SECOND))
        self.assertFalse(fits(dict(pair, secondEnd=2*SECOND), 0, 3*SECOND))

    def test_prior_land_charges_are_retained_only_on_the_same_turn(self):
        calls = [dict(route="LAND", elapsed=2*SECOND, turn=3)]
        calls.extend(dict(route="MAIN", candidates=2, elapsed=600, turn=t,
                          firstPass=500, firstPair=500) for t in (3, 4))
        timings = [dict(slot="s", call=i, turn=i+1, remaining=0 if i == 2 else 2*SECOND,
                        setup=20, firstEnd=200, check=210, projected=390, secondEnd=500,
                        firstScored=True, secondScored=True) for i in (2, 3)]
        game = dict(slot=dict(id="s"), calls=calls)
        result = screen([game], timings)
        self.assertEqual([(x["two"], x["three"]) for x in result], [(False, True), (True, True)])
        timings[1]["remaining"] = 0
        with self.assertRaisesRegex(ValueError, "prior charge"):
            screen([game], timings)
