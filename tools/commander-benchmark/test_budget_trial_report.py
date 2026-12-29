import tempfile
import unittest
from pathlib import Path

from budget_trial_report import common_inputs, outcomes, record_home
from prepare_first_run import file_entry


class MatchedBudgetTest(unittest.TestCase):
    def test_later_reactive_fallback_and_unopposed_decision_are_not_pairs(self):
        def call(comparison, reason, remaining, route, rounds=None):
            return dict(comparison=comparison, reason=reason, pairedRounds=rounds, rollouts=2,
                        gate="ALLOWED", disposition=dict(route=route),
                        turnClock=dict(remainingNanos=remaining, turnBudgetNanos=2000))
        result = outcomes([call("PAIRED", "override", 2000, "MAIN", 1),
                           call("FALLBACK", "no-time", 300, "RESPOND"),
                           call("NO_LIVE_PAIR", "kept-heuristic", 2000, "MAIN"),
                           call("PRUNED_PAIR", "hold", 1500, "END_STEP", 2)])
        self.assertEqual(result["paired"], 2)
        self.assertEqual(result["pairedReasons"], {"override": 1, "hold": 1})
        self.assertEqual(result["laterComparisons"], {"FALLBACK": 1, "PRUNED_PAIR": 1})
        self.assertEqual(result["laterRoutes"], {"RESPOND": 1, "END_STEP": 1})

    def test_trial_homes_resolve_relative_to_child_and_reject_aliases(self):
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            (root / "original").mkdir()
            (root / "alias").symlink_to(root / "original", target_is_directory=True)
            homes = set()

            def register(path):
                record_home(homes, dict(workingDirectory=tmp, javaCommand=["java", f"-Duser.home={path}"]))

            register(root / "original")
            for alias in ("original", "alias", "original/../original"):
                with self.assertRaisesRegex(ValueError, "reused"):
                    register(alias)
            register("new")
            self.assertEqual(len(homes), 2)

    def test_pair_may_change_homes_and_budget_but_not_heap_or_deck_or_inspection_content(self):
        with tempfile.TemporaryDirectory() as tmp:
            path = Path(tmp) / "inspection.json"
            path.write_text("original")
            def config(ms, heap="1g", deck="first"):
                return dict(javaCommand=["java", "-Xmx" + heap, "-Duser.home=" + ms,
                                         "-Dforge.benchmark.turnClock=operations",
                                         "-Dforge.benchmark.decisionMs=" + ms],
                            propertiesDigest=ms, buildFiles=[file_entry(path)], deckFiles=[deck])
            base = common_inputs(config("450"), path, "450")
            self.assertEqual(base, common_inputs(config("750"), path, "750"))
            self.assertNotEqual(base, common_inputs(config("750", heap="3g"), path, "750"))
            self.assertNotEqual(base, common_inputs(config("750", deck="second"), path, "750"))
            mismatched = config("750")
            with self.assertRaisesRegex(ValueError, "command"):
                common_inputs(mismatched, path, "450")
            path.write_text("different")
            with self.assertRaisesRegex(ValueError, "inspection"):
                common_inputs(mismatched, path, "750")
