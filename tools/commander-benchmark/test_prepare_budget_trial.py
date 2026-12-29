from copy import deepcopy
from pathlib import Path
import unittest

from prepare_budget_trial import BUDGET, TURN, trial_command, trial_digest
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
