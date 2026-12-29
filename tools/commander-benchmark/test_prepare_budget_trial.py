from copy import deepcopy
from pathlib import Path
import unittest

from prepare_budget_trial import BUDGET, TURN, frozen_trial, trial_command, trial_digest
from schedule import digest


class BudgetTrialTest(unittest.TestCase):
    def test_command_preserves_runtime_and_rejects_unguarded_or_duplicate_requests(self):
        args = ["java", "-Duser.home=old", "-Xmx1g", "-Dforge.benchmark.turnClock=operations"]
        result = trial_command(args, Path("/trial"), "750")
        self.assertEqual(result, ["java", "-Xmx1g", args[-1], "-Dforge.benchmark.decisionMs=750",
                                  "-Duser.home=/trial/home"])
        for bad in (args[:-1], args + [args[-1]], result):
            with self.assertRaisesRegex(ValueError, "operations"):
                trial_command(bad, Path("/other"), "450")

    def test_longer_decision_request_is_scoped_to_explicit_four_second_turns(self):
        args = ["java", "-Duser.home=old", "-Dforge.benchmark.turnClock=operations"]
        command = trial_command(args, Path("/trial"), "1500", "4000")
        self.assertEqual(frozen_trial(command), ("1500", "4000"))
        for turn in (None, "2000", "3000", "5000"):
            with self.assertRaisesRegex(ValueError, "budget combination"):
                trial_command(args, Path("/trial"), "1500", turn)
        with self.assertRaisesRegex(ValueError, "budget combination"):
            frozen_trial([s for s in command if not s.startswith("-Dforge.benchmark.turnMs=")])

    def test_turn_trial_requires_fixed_decision_and_single_operations_treatment(self):
        args = ["java", "-Duser.home=old", "-Dforge.benchmark.turnClock=operations"]
        for turn in ("2000", "3000", "4000", "5000"):
            command = trial_command(args, Path("/trial"), "750", turn)
            self.assertEqual(frozen_trial(command), ("750", turn))
        level = "-Dforge.benchmark.turnMs=3000"
        decision = "-Dforge.benchmark.decisionMs=750"
        for invalid in (args + [level], args + [level, decision, level],
                        args + [decision, "-Dforge.benchmark.turnMs=3500"],
                        args + [level, "-Dforge.benchmark.decisionMs=450"],
                        args[:-1] + [decision, level]):
            with self.assertRaises(ValueError):
                frozen_trial(invalid)

    def test_turn_trial_rejects_a_seat_still_using_the_default_allowance(self):
        profile = {BUDGET: "450", TURN: "2000"}
        original = dict(participants=[dict(seat=i, properties=profile.copy()) for i in range(1, 5)])
        trial = deepcopy(original)
        for seat in trial["participants"]:
            seat["properties"] = {BUDGET: "750", TURN: "4000"}
        self.assertEqual(trial_digest(original, trial, digest(profile), "750", "4000"),
                         digest({BUDGET: "750", TURN: "4000"}))
        trial["participants"][2]["properties"][TURN] = "2000"
        with self.assertRaisesRegex(ValueError, "inspection changed"):
            trial_digest(original, trial, digest(profile), "750", "4000")

    def test_empty_or_overriding_home_is_rejected_before_inspection(self):
        args = ["java", "-Dforge.benchmark.turnClock=operations"]
        for homes in (["-Duser.home="], ["-Duser.home=old", "-Duser.home"],
                      ["-Duser.home=first", "-Duser.home=second"]):
            with self.assertRaisesRegex(ValueError, "isolated home"):
                trial_command(args + homes, Path("/trial"), "450")

    def test_inspection_rejects_one_stale_seat_or_other_changed_inputs(self):
        profile = {BUDGET: "450", TURN: "2000", "rollouts": "4"}
        original = dict(participants=[dict(seat=i, properties=profile.copy()) for i in range(1, 5)],
                        formatChecks=[dict(printed="same")])
        trial = deepcopy(original)
        for seat in trial["participants"]:
            seat["properties"][BUDGET] = "750"
        self.assertEqual(trial_digest(original, trial, digest(profile), "750"),
                         digest({**profile, BUDGET: "750"}))
        for key, value in [(BUDGET, "450"), (TURN, "3000"), ("rollouts", "5")]:
            bad = deepcopy(trial)
            bad["participants"][3]["properties"][key] = value
            with self.assertRaisesRegex(ValueError, "inspection changed"):
                trial_digest(original, bad, digest(profile), "750")
        trial["formatChecks"][0]["printed"] = "different"
        with self.assertRaisesRegex(ValueError, "inspection changed"):
            trial_digest(original, trial, digest(profile), "750")
