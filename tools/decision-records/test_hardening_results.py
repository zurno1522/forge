import unittest

from hardening.run import normal_game_millis


class HardeningResultTest(unittest.TestCase):
    def test_no_trace_measurement_rejects_a_failed_game_among_natural_results(self):
        win = 'Game Result: Game 1 ended in 123 ms. Ai(1)-Doctor Who has won!'
        draw = 'Game Result: Game 2 ended in a Draw! Took 456 ms.'
        self.assertEqual(normal_game_millis([win, draw], 'NONE'), [123, 456])
        for status in ('TIMEOUT', 'EXCEPTION'):
            with self.subTest(status=status), self.assertRaisesRegex(RuntimeError, status):
                normal_game_millis([win, f'Game Result: Game 2 execution {status}. Took 456 ms.'], 'NONE')
