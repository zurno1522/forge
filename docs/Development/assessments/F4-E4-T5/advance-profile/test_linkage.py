import unittest

from check import Marker
from linkage import Advance, Turn, anchors, link


def call(turn, seat, *offsets):
    checks = [{"site": site + "_ADVANCE", "offsetNanos": offset}
              for site, offset in zip(("BEFORE", "AFTER") * len(offsets), offsets)]
    attempt = {"round": 2, "candidate": 3, "work": {"checks": checks, "checksTruncated": False}}
    return {"turn": turn, "seat": seat, "evidence": {"attempts": [attempt] if offsets else []}}


def marks(start, offset=5):
    return [Marker(start, start + 1, "open", offset, 8),
            Marker(start + 10, start + 11, "close", offset + 10, 8)]


class AdvanceLinkageTest(unittest.TestCase):
    turns = [Turn(1, 100, 200), Turn(2, 210, 300)]

    def test_repeated_offsets_across_turns_and_multiple_advances_per_attempt(self):
        calls = [call(1, 4), call(1, 4, 5, 15, 20, 30), call(1, 2, 6, 16), call(2, 4, 5, 15)]
        markers = marks(220) + marks(170, 20) + marks(120) + marks(140, 6)
        result = link(anchors(calls), self.turns, markers)
        self.assertEqual(result, {
            Advance(1, 4, 2, 2, 3, 1): tuple(marks(120)),
            Advance(1, 4, 2, 2, 3, 2): tuple(marks(170, 20)),
            Advance(1, 2, 1, 2, 3, 1): tuple(marks(140, 6)),
            Advance(2, 4, 1, 2, 3, 1): tuple(marks(220))})

    def test_rejects_collisions_even_when_different_seats_have_different_end_offsets(self):
        with self.assertRaisesRegex(ValueError, "ambiguous progress"):
            anchors([call(1, 4, 5, 15), call(1, 2, 5, 18)])

    def test_does_not_complete_a_stopped_or_truncated_attempt(self):
        with self.assertRaisesRegex(ValueError, "unclosed"):
            anchors([call(1, 4, 5)])
        truncated = call(1, 4, 5, 15)
        truncated["evidence"]["attempts"][0]["work"]["checksTruncated"] = True
        with self.assertRaisesRegex(ValueError, "truncated"):
            anchors([truncated])

    def test_same_offsets_do_not_override_turn_window_caller_or_data_loss(self):
        lookup = anchors([call(1, 4, 5, 15)])
        a, b = marks(110)
        for markers in (marks(100), marks(189), marks(220), [a], [a, b._replace(thread=9)],
                        marks(110) + marks(150)):
            with self.subTest(markers=markers), self.assertRaises(ValueError):
                link(lookup, self.turns, markers)
        with self.assertRaisesRegex(ValueError, "data loss"):
            link(lookup, self.turns, [a, b], loss=True)

    def test_matching_offsets_cannot_mask_out_of_order_calls(self):
        lookup = anchors([call(1, 2, 5, 15), call(1, 2, 10, 20)])
        with self.assertRaisesRegex(ValueError, "reordered"):
            link(lookup, self.turns, marks(120, 10) + marks(150))
