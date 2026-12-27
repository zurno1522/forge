import unittest

from capacity import minimum


def row(turn, calls=0):
    return dict(kind="TURN_BEGAN" if turn else "MATCH_END", turn=turn,
                activity=[dict(seat=s, priorityCalls=calls if s == 3 else 0) for s in range(1, 5)])


class Capacity(unittest.TestCase):
    def test_closing_row_counts_final_turn_with_reordered_seats(self):
        end = row(0, 90)
        end["activity"].reverse()
        self.assertEqual(minimum([row(1), row(2, 30), end]),
                         dict(turns=2, calls=90, minimumEdges=366, largestTurnMinimum=243,
                              overFixtureLimitByTurn=None))

    def test_exactly_full_is_distinct_from_overflow_on_a_turn_without_priority(self):
        openings = [row(1), row(2, 500), row(3, 1000), row(4, 1500)]
        full = minimum(openings + [row(0, 2045)])
        self.assertEqual(full["minimumEdges"], 8192)
        self.assertIsNone(full["overFixtureLimitByTurn"])
        overflow = minimum(openings + [row(5, 2045), row(0, 2045)])
        self.assertEqual(overflow["overFixtureLimitByTurn"], 5)
        self.assertEqual(overflow["minimumEdges"], 8195)

    def test_counter_loss_cannot_be_hidden_by_increase_on_another_seat(self):
        end = row(0, 3)
        end["activity"][0]["priorityCalls"] = 10
        with self.assertRaisesRegex(ValueError, "counter"):
            minimum([row(1), row(2, 4), end])

    def test_missing_interval_or_unattributable_pre_turn_calls(self):
        for rows in ([row(1), row(3), row(0)], [row(1), row(2)], [row(1, 1), row(0, 1)]):
            with self.subTest(rows=rows), self.assertRaises(ValueError):
                minimum(rows)
