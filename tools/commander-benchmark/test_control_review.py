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

    def test_activity_distinguishes_partners_actors_and_cast_origins_even_on_timeout(self):
        actor, opponent = {"id": 14}, {"id": 16}
        partner = {"id": 61, "name": "Partner"}
        doctor = {"id": 62, "name": "Doctor"}
        spell = dict(type="STACK_ADDED", turn=1, kind="SPELL", player=actor, copied=False,
                     source=doctor, castFrom={"zone": "Command"})
        activation = dict(type="STACK_ADDED", turn=1, kind="ACTIVATED_ABILITY", player=actor,
                          source=partner, copied=False)
        self.events = self.events[:3] + [
            spell, dict(spell, copied=True), dict(spell, source={"name": "Other"},
                                                castFrom={"zone": "Exile", "player": opponent}),
            dict(spell, source={"name": "Other"}, castFrom={"zone": "Hand"}),
            dict(type="STACK_ADDED", turn=1, kind="SPELL", player=actor, copied=False, source=partner),
            activation, dict(activation, copied=True), dict(activation, player=opponent),
            dict(activation, kind="TRIGGERED_ABILITY", source=doctor),
            dict(type="ATTACKERS_DECLARED", turn=1, player=actor, groups=[
                {"attackers": [doctor, {"name": "Other"}]}, {"attackers": [partner]}]),
            dict(type="ATTACKERS_DECLARED", turn=1, player=actor, groups=[{"attackers": [partner]}])]
        self.write("TIMEOUT")
        legacy = review(self.plan, [self.path])["games"][0]
        self.assertNotIn("activity", legacy["seats"][2])
        game = review(self.plan, [self.path], activity=True)["games"][0]
        self.assertIsNone(game["winnerParticipantId"])
        one, two, three, _ = game["seats"]
        self.assertEqual(three["spellsCast"], 4)
        self.assertEqual(three["activity"]["castsByZone"], {"Command": 1, "Exile": 1, "Hand": 1, "UNKNOWN": 1})
        self.assertEqual(three["activity"]["byCommanderName"], {
            "Doctor": {"attacks": 1, "activations": 0, "triggers": 1},
            "Partner": {"attacks": 2, "activations": 1, "triggers": 0}})
        self.assertEqual(one["activity"]["byCommanderName"]["Partner"]["activations"], 1)
        self.assertEqual(two["activity"]["byCommanderName"]["Partner"]["activations"], 0)
        self.assertEqual(game["seats"][2]["commanderNameCasts"], ["Doctor", "Partner"])

    def test_activity_refuses_stale_combat_and_ambiguous_copy_flags(self):
        self.events = self.events[:3] + [
            dict(type="ATTACKERS_DECLARED", player={"id": 14}, turn=2, groups=[])]
        self.write("TIMEOUT")
        with self.assertRaisesRegex(ValueError, "unexpected global turn"):
            review(self.plan, [self.path], activity=True)
        self.events[-1] = dict(type="STACK_ADDED", player={"id": 14}, turn=1,
                               kind="TRIGGERED_ABILITY", copied=0, source={"name": "Doctor"})
        self.write("TIMEOUT")
        with self.assertRaisesRegex(ValueError, "copy flag"):
            review(self.plan, [self.path], activity=True)

    def test_pre_registration_failure_has_no_observed_activity_counts(self):
        self.events = self.events[:1]
        self.write("EXCEPTION")
        result = review(self.plan, [self.path], activity=True)
        game, missing, *_ = result["games"]
        self.assertEqual(game["status"], "EXCEPTION")
        self.assertTrue(all(seat["activity"] is None for seat in game["seats"]))
        self.assertEqual(missing["status"], "MISSING_TRACE")
        self.assertNotIn("seats", missing)

    def test_land_origins_require_a_matching_entry_and_a_confirmed_play(self):
        actor, other = {"id": 14}, {"id": 16}
        land = {"name": "Forest", "id": 8}
        twin = dict(land, id=9)
        enter = dict(type="ZONE_CHANGE", turn=1, card=land,
                     to={"zone": "Battlefield", "player": actor}, **{"from": {"zone": "Exile"}})
        play = dict(type="LAND_PLAYED", turn=1, player=actor, land=land)
        self.events = self.events[:3] + [
            enter, dict(enter, card=twin, **{"from": {"zone": "Library"}}), play,
            # A blink or ramp transfer alone is not a play. A second play cannot reuse the first entry.
            play, enter, dict(enter, to={"zone": "Hand"}), play,
            enter, dict(play, player=other), dict(type="TURN_ENDED", turn=1),
            dict(type="TURN_BEGAN", turn=2, player=actor), dict(play, turn=2, land=twin),
            dict(enter, turn=2, **{"from": {"zone": "Hand"}}), dict(play, turn=2)]
        self.write("TIMEOUT")
        game = review(self.plan, [self.path], activity=True)["games"][0]
        one, _, three, _ = game["seats"]
        self.assertEqual(three["activity"]["landsByZone"], {"Exile": 1, "Hand": 1, "UNKNOWN": 3})
        self.assertEqual(one["activity"]["landsByZone"], {"UNKNOWN": 1})
        self.assertEqual(three["landsByOwnTurn"], [3, 2])
        self.assertEqual(three["activity"]["castsByZone"], {})
