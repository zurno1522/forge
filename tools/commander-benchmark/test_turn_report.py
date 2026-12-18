import gzip
import hashlib
import json
from pathlib import Path
import tempfile
import unittest

from turn_report import summarize


class TurnFixture(unittest.TestCase):
    def setUp(self):
        directory = tempfile.TemporaryDirectory()
        self.addCleanup(directory.cleanup)
        self.path = Path(directory.name) / "game.jsonl.gz"
        # Two different lists share the same commander. Engine ids and
        # participant ids have deliberately different orderings.
        players = [{"participantId": i, "player": {"id": 17 - i}} for i in range(1, 5)]
        self.header = dict(type="RUN_STARTED", streamKind="FULL_GAME_TRACE", eventIndexMode="CONTIGUOUS",
                           gameType="Commander", runMode="GAMES", requestedGames=1, seed=18,
                           pilotMode="HEURISTIC", engineRevision="UNKNOWN", participants=[
                               dict(participantId=i, aiProfile="Default",
                                    deck={"Commander": [{"name": "Doctor"}, {"name": "Partner"}],
                                          "Main": [{"name": str(i)}]}) for i in range(1, 5)])
        self.events = [dict(type="SHUFFLE", player={"id": 13}),
                       dict(type="GAME_STARTED", players=players[::-1]),
                       dict(type="TURN_BEGAN", turn=1, player={"id": 14}),
                       dict(type="TURN_ENDED", turn=1),
                       dict(type="TURN_ENDED", turn=1),
                       dict(type="TURN_BEGAN", turn=2, player={"id": 14}),
                       dict(type="PLAYER_DAMAGED", turn=2, player={"id": 16}, combat=False, amount=1),
                       dict(type="PLAYER_DAMAGED", turn=2, player={"id": 16}, combat=True, amount=21),
                       dict(type="PLAYER_LOST", turn=2, player={"id": 16}, lossReason="CommanderDamage"),
                       dict(type="PLAYER_LOST", turn=2, player={"id": 15}, lossReason="LifeReachedZero"),
                       dict(type="TURN_ENDED", turn=2),
                       dict(type="TURN_BEGAN", turn=3, player={"id": 13}),
                       dict(type="PLAYER_LOST", turn=3, player={"id": 14}, lossReason="LifeReachedZero"),
                       dict(type="GAME_OUTCOME", draw=False, winners=[players[3]], lastTurnNumber=3)]

    def write(self, status="NORMAL", finish=True):
        events = self.events + [dict(type="GAME_EXECUTION_FINISHED", status=status)]
        rows = [self.header] + [dict(game=1, eventIndex=i, **r) for i, r in enumerate(events, 1)]
        if finish:
            rows.append(dict(type="RUN_FINISHED", gamesAttempted=1, status=status,
                             gamesNormal=int(status == "NORMAL"), gamesTimedOut=int(status == "TIMEOUT"),
                             gamesFailed=int(status == "EXCEPTION")))
        raw = b"".join(json.dumps(row).encode() + b"\n" for row in rows)
        self.path.write_bytes(gzip.compress(raw))
        return hashlib.sha256(raw).hexdigest()


class TurnReportTest(TurnFixture):
    def test_extra_turns_repeated_cleanup_same_turn_losses_and_unfinished_winning_turn(self):
        sha = self.write()
        game = summarize(self.path)
        self.assertEqual(game["traceSha256"], sha)
        self.assertEqual(game["winnerParticipantId"], 4)
        self.assertEqual(game["firstLoss"], {"globalTurn": 2, "participantId": 1, "turnsBegun": [0, 0, 2, 0],
                                             "turnsEnded": [0, 0, 1, 0]})
        first, second, third, winner = game["seats"]
        self.assertNotEqual(first["deckSha256"], second["deckSha256"])
        self.assertEqual(first["commanders"], ["Doctor", "Partner"])
        self.assertEqual(first["loss"]["reason"], "CommanderDamage")
        self.assertEqual(first["firstCombatDamageTaken"]["turnsEnded"], 0)
        self.assertEqual(second["loss"]["globalTurn"], 2)
        self.assertIsNone(second["firstCombatDamageTaken"])
        self.assertEqual(third["loss"]["turnsEnded"], 2)
        self.assertEqual((winner["turnsBegun"], winner["turnsEnded"]), (1, 0))

    def test_timeout_draw_retains_prior_loss_without_imputing_a_winner_or_natural_draw(self):
        self.events = self.events[:9] + [dict(type="GAME_OUTCOME", draw=True, winners=[], lastTurnNumber=2)]
        self.write("TIMEOUT")
        game = summarize(self.path)
        self.assertEqual(game["status"], "TIMEOUT")
        self.assertIsNone(game["draw"])
        self.assertIsNone(game["winnerParticipantId"])
        self.assertEqual(game["firstLoss"]["globalTurn"], 2)
        self.assertIsNone(game["seats"][1]["loss"])
        self.write()
        self.assertIs(summarize(self.path)["draw"], True)

    def test_unobserved_loss_stays_unknown_on_early_failure(self):
        self.events = self.events[:1]
        self.write("EXCEPTION")
        game = summarize(self.path)
        self.assertIsNone(game["firstLoss"])
        self.assertEqual(game["observedGlobalTurns"], 0)
        self.assertEqual(len(game["seats"]), 4)

    def test_inconsistent_identity_order_and_terminal_evidence_are_refused(self):
        self.write(finish=False)
        with self.assertRaisesRegex(ValueError, "execution status"):
            summarize(self.path)
        for index, changes, reason in ((2, dict(turn=3), "unexpected turn"),
                                        (3, dict(type="TURN_BEGAN", turn=2, player={"id": 13}), "unexpected turn"),
                                        (8, dict(player={"id": 99}), "unregistered"),
                                        (11, dict(player={"id": 16}), "eliminated"),
                                        (13, dict(lastTurnNumber=5), "outcome"),
                                        (13, dict(winners=[{"participantId": 1, "player": {"id": 13}}]), "winner")):
            with self.subTest(reason=reason):
                old = self.events[index]
                self.events[index] = dict(old, **changes)
                self.write()
                with self.assertRaisesRegex(ValueError, reason):
                    summarize(self.path)
                self.events[index] = old
