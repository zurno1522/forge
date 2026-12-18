from control_review import review
from schedule import digest
from test_schedule import pod_plan
from test_turn_report import TurnFixture


class ControlReviewTest(TurnFixture):
    def setUp(self):
        super().setUp()
        self.plan = pod_plan()
        self.plan.update(condition="H/H", decks=[digest(p["deck"]) for p in self.header["participants"]])
        self.header["seed"] = self.plan["blocks"][0]["seed"]

    def test_rotations_follow_exact_seats_and_seed_even_with_shared_commander_and_reverse_input(self):
        self.write()
        first = self.path
        self.path = first.with_name("second.jsonl.gz")
        participants = self.header["participants"]
        decks = [p["deck"] for p in participants]
        for seat, deck in zip(participants, decks[-1:] + decks[:-1]):
            seat["deck"] = deck
        self.events = self.events[:2]
        self.write("TIMEOUT")
        output = review(self.plan, [self.path, first])
        self.assertEqual(output["statuses"], {"NORMAL": 1, "TIMEOUT": 1, "MISSING_TRACE": 2})
        game, interrupted, *missing = output["games"]
        self.assertEqual(game["id"], "0/0/control")
        self.assertEqual(game["startingParticipantId"], 3)
        self.assertEqual(game["winnerParticipantId"], 4)
        self.assertEqual(interrupted["id"], "0/1/control")
        self.assertIsNone(interrupted["startingParticipantId"])
        self.assertIsNone(interrupted["winnerParticipantId"])
        self.assertEqual([r["id"] for r in missing], ["0/2/control", "0/3/control"])
        with self.assertRaisesRegex(ValueError, "duplicate"):
            review(self.plan, [first, first])
        self.header["engineRevision"] = "different"
        self.write("TIMEOUT")
        with self.assertRaisesRegex(ValueError, "mixed reported engine revisions"):
            review(self.plan, [first, self.path])
        self.header["seed"] += 2**48
        self.write("TIMEOUT")
        with self.assertRaisesRegex(ValueError, "foreign"):
            review(self.plan, [self.path])

    def test_controller_follow_up_excludes_copies_abilities_and_other_players(self):
        owner = {"id": 16}
        controller = {"id": 14}
        cast = dict(type="STACK_ADDED", player=controller, turn=1, kind="SPELL", copied=False,
                    source={"name": "Partner"})
        loss = dict(type="CARD_DESTROYED", turn=1, controller=controller, owner=owner,
                    cause={"source": {"name": "Removal"}}, card={"name": "Threat"})
        self.events[3:3] = [
            dict(type="LAND_PLAYED", turn=1, player=controller),
            dict(type="LAND_PLAYED", turn=1, player=controller),
            loss, dict(loss, card={"name": "Second"}), dict(loss, cause={"source": None}),
            dict(cast, player=owner), dict(cast, copied=True), dict(cast, kind="TRIGGERED_ABILITY"),
            cast, dict(cast, source={"name": "Later spell"}), loss]
        self.events = self.events[:14]
        self.write("TIMEOUT")
        game = review(self.plan, [self.path])["games"][0]
        own, _, affected, _ = game["seats"]
        self.assertEqual(own["sourcedDestructions"], [])
        self.assertEqual(affected["landsByOwnTurn"], [2])
        self.assertEqual(affected["spellsCast"], 2)
        self.assertEqual(affected["commanderNameCasts"], ["Partner"])
        first, second, censored = affected["sourcedDestructions"]
        self.assertEqual(first["source"], "Removal")
        self.assertEqual(first["nextSpell"], {"turn": 1, "name": "Partner"})
        self.assertEqual(second["nextSpell"], first["nextSpell"])
        self.assertIsNone(censored["nextSpell"])

    def test_opening_land_counts_follow_personal_turns_and_reject_stale_events(self):
        self.events = self.events[:3]
        player = self.events[2]["player"]
        for turn in range(1, 5):
            if turn > 1:
                self.events.append(dict(type="TURN_BEGAN", player=player, turn=turn))
            if turn != 2:
                self.events.append(dict(type="LAND_PLAYED", player=player, turn=turn))
            self.events.append(dict(type="TURN_ENDED", turn=turn))
        self.write("TIMEOUT")
        seat = review(self.plan, [self.path])["games"][0]["seats"][2]
        self.assertEqual(seat["landsByOwnTurn"], [1, 0, 1])
        self.events[-2]["turn"] = 3
        self.write("TIMEOUT")
        with self.assertRaisesRegex(ValueError, "unexpected global turn"):
            review(self.plan, [self.path])

    def test_elimination_records_only_current_turn_hits_and_latest_entry_for_each_source(self):
        first, second = {"id": 16}, {"id": 15}
        creature = {"name": "Dragon", "id": 1}
        twin = dict(creature, id=2)
        enter = dict(type="ZONE_CHANGE", card=creature, to={"zone": "Battlefield"})
        leave = dict(enter, to={"zone": "Exile"})
        hit = dict(type="PLAYER_DAMAGED", turn=2, player=first, combat=True, amount=4, source=creature)
        self.events = self.events[:2] + [
            enter, dict(enter, card=twin),
            dict(type="TURN_BEGAN", turn=1, player=first),
            dict(hit, turn=1), dict(type="TURN_ENDED", turn=1),
            dict(type="TURN_BEGAN", turn=2, player={"id": 14}),
            leave, enter, hit, dict(hit, source=twin),
            dict(hit, player=second, source=twin), leave, dict(hit, player=second),
            dict(hit, combat=False), dict(hit, amount=0),
            dict(type="PLAYER_LOST", turn=2, player=first),
            dict(type="PLAYER_LOST", turn=2, player=second),
            dict(type="TURN_ENDED", turn=2), dict(type="TURN_BEGAN", turn=3, player={"id": 14})]
        self.write("TIMEOUT")
        one, two, *_ = review(self.plan, [self.path])["games"][0]["seats"]
        for seat, counts in ((one, [0, 1]), (two, [0, None])):
            hits = seat["loss"]["combatDamageThisTurn"]
            self.assertEqual([h["recipientTurnsBegunSinceEntry"] for h in hits], counts)
            self.assertEqual([h["amount"] for h in hits], [4, 4])

    def test_reject_unrelated_policy_and_list_before_reviewing_pod(self):
        self.write()
        for changes in (dict(condition="H/M"), dict(partition="evaluation")):
            with self.assertRaisesRegex(ValueError, "development H/H"):
                review(dict(self.plan, **changes), [self.path])
        self.header["pilotMode"] = "MONTE_CARLO"
        self.write()
        with self.assertRaisesRegex(ValueError, "Default heuristic"):
            review(self.plan, [self.path])
        self.header["pilotMode"] = "HEURISTIC"
        self.header["participants"][0]["deck"]["Main"][0]["name"] = "Substitution"
        self.write()
        with self.assertRaisesRegex(ValueError, "foreign"):
            review(self.plan, [self.path])
