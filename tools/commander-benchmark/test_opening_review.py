import gzip
import hashlib
import json

from opening_review import review
from schedule import digest
from test_schedule import pod_plan
from test_turn_report import TurnFixture


class OpeningReviewTest(TurnFixture):
    def setUp(self):
        super().setUp()
        self.left = pod_plan()
        self.left.update(condition="H/H", decks=[digest(p["deck"]) for p in self.header["participants"]])
        self.header["seed"] = self.left["blocks"][0]["seed"]
        self.cards = ["Forest"] * 4 + ["Island"] * 3
        self.players = [{"id": 17 - i} for i in range(1, 5)]
        self.deals = [dict(type="ZONE_CHANGE", to={"zone": "Hand", "player": p},
                           card={"name": name}, **{"from": {"zone": "Library", "player": p}})
                      for p in self.players for name in self.cards]
        self.keeps = [dict(type="STARTING_HAND_FINALIZED", player=p, handSize=7, mulligans=0,
                           cards=[{"name": n} for n in reversed(self.cards)]) for p in self.players]
        self.events[2:2] = self.deals + self.keeps
        self.write()
        self.first = self.path
        self.path = self.path.with_name("replacement.jsonl.gz")
        self.header["participants"][1]["deck"]["Main"][0]["name"] = "Replacement"
        self.right = dict(self.left, decks=[digest(p["deck"]) for p in self.header["participants"]])

    def test_correlates_ordered_deals_and_unordered_keeps_after_redraw(self):
        # One draw order changes, another player redraws into a different
        # count of the very same card names. Both stay in the comparison.
        self.events[2], self.events[8] = self.events[8], self.events[2]
        self.events.insert(30, dict(type="SHUFFLE", player=self.players[2]))
        self.keeps[2]["mulligans"] = 1
        self.keeps[2]["cards"][0]["name"] = "Forest"
        self.write("TIMEOUT")
        result = review(self.left, self.right, [self.path, self.first])
        self.assertNotIn("Island", json.dumps(result))
        pair, *missing = result["pairs"]
        self.assertEqual(pair["right"]["status"], "TIMEOUT")
        self.assertEqual(pair["right"]["mulligans"], [0, 0, 1, 0])
        self.assertEqual([(p["seat"], p["sameDeal"], p["sameKeep"]) for p in pair["unchangedSeats"]],
                         [(1, False, True), (3, True, False), (4, True, True)])
        self.assertEqual(len(missing), 3)
        for m in missing:
            self.assertEqual(m["left"]["status"], "MISSING_TRACE")
            self.assertTrue(all(p["sameKeep"] is None and p["sameDeal"] is None for p in m["unchangedSeats"]))

    def test_failure_during_dealing_leaves_partial_observations_unknown(self):
        self.events = self.events[:11]
        self.write("EXCEPTION")
        pair = review(self.left, self.right, [self.first, self.path])["pairs"][0]
        self.assertEqual(pair["right"]["status"], "EXCEPTION")
        self.assertEqual([seat["sameDeal"] for seat in pair["unchangedSeats"]], [True, None, None])
        self.assertTrue(all(seat["sameKeep"] is None for seat in pair["unchangedSeats"]))

    def test_truncated_game_preserves_only_the_verified_opening(self):
        self.write()
        lines = gzip.decompress(self.path.read_bytes()).splitlines(keepends=True)
        start = next(i for i, line in enumerate(lines) if json.loads(line)["type"] == "TURN_BEGAN")
        prefix = b"".join(lines[:start + 1])
        self.path.write_bytes(gzip.compress(prefix + b'{"type":"ZONE_CHANGE"'))
        with self.assertRaises(ValueError):
            review(self.left, self.right, [self.path])
        result = review(self.left, self.right, [self.first, self.path], opening_only=True)
        self.assertEqual(result["version"], "COMMANDER_OPENING_PREFIX_V1")
        pair = result["pairs"][0]
        self.assertTrue(all(s["sameKeep"] for s in pair["unchangedSeats"]))
        self.assertEqual(pair["left"]["status"], "OPENING_ONLY")
        self.assertEqual(pair["right"], {"status": "OPENING_ONLY", "startingParticipantId": 3,
                                         "mulligans": [0] * 4, "openingSha256": hashlib.sha256(prefix).hexdigest()})

    def test_prefix_requires_first_turn_and_contiguous_events_even_after_all_hands(self):
        self.events = self.events[:34]
        self.write("TIMEOUT")
        with self.assertRaisesRegex(ValueError, "missing first turn"):
            review(self.left, self.right, [self.path], opening_only=True)
        self.events.append(dict(type="TURN_BEGAN", turn=1, player=self.players[2]))
        self.write()
        lines = gzip.decompress(self.path.read_bytes()).splitlines(keepends=True)
        self.path.write_bytes(gzip.compress(b"".join(lines[:1] + lines[2:])))
        with self.assertRaisesRegex(ValueError, "out-of-order"):
            review(self.left, self.right, [self.path], opening_only=True)

    def test_wrong_library_does_not_count_as_an_initial_card(self):
        self.deals[0]["from"]["player"] = self.players[1]
        self.write()
        with self.assertRaisesRegex(ValueError, "library"):
            review(self.left, self.right, [self.path])

    def test_rejects_unsupported_redraw_and_unexplained_hand_change(self):
        self.keeps[0]["mulligans"] = 1
        self.write()
        with self.assertRaisesRegex(ValueError, "redraw history"):
            review(self.left, self.right, [self.path])
        self.keeps[0]["mulligans"] = 0
        self.keeps[0]["cards"][0]["name"] = "Unexpected"
        self.write()
        with self.assertRaisesRegex(ValueError, "contradicts deal"):
            review(self.left, self.right, [self.path])

    def test_no_pairing_across_revisions_foreign_seeds_or_duplicate_traces(self):
        with self.assertRaisesRegex(ValueError, "one deck substitution"):
            review(self.left, self.left, [self.first])
        with self.assertRaisesRegex(ValueError, "duplicate"):
            review(self.left, self.right, [self.first, self.first])
        self.header["engineRevision"] = "other"
        self.write()
        with self.assertRaisesRegex(ValueError, "mixed engine"):
            review(self.left, self.right, [self.first, self.path])
        self.header["seed"] += 1 << 48
        self.write()
        with self.assertRaisesRegex(ValueError, "foreign"):
            review(self.left, self.right, [self.path])
