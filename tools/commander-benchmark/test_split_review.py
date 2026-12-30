import json
from pathlib import Path
import subprocess
import sys
import tempfile
import unittest

from prepare_first_run import research_plan
from schedule import build_schedule, digest, load_json
from split_review import HISTORY, LINEUP, review


class SplitReviewTest(unittest.TestCase):
    def setUp(self):
        self.lineup = load_json(LINEUP)
        decks = self.lineup["decks"]
        self.config = {
            "version": "COMMANDER_DEV_EXECUTION_V2",
            "propertiesDigest": self.lineup["propertiesDigest"],
            "buildFiles": [{"kind": "DIRECTORY_TREE_V1", "path": "/res/" + name, "sha256": value}
                           for name, value in self.lineup["resourceTrees"].items()]
                          + [{"path": "/snapshot/" + d["file"], "sha256": d["fileSha256"]} for d in decks],
            "deckFiles": {d["deckSha256"]: {"sha256": d["registrationSha256"],
                                            "printingsDigest": d["printingsDigest"]} for d in decks}}
        self.history = sorted({n for seeds in load_json(HISTORY)["sources"].values() for n in seeds})
        self.calibration = self.plan("calibration", [-50], [60, 61])
        self.evaluation = self.plan("evaluation", [60, 61], [-50])

    def plan(self, role, seeds, other):
        return {"version": "COMMANDER_PLAN_V1", "partition": role, "condition": "H/M",
                "decks": list(self.config["deckFiles"]), "executionConfigDigest": digest(self.config),
                "blocks": [{"seed": n, "opponentOrder": i, "candidateFirst": bool(i % 2)}
                           for i, n in enumerate(seeds)],
                "excludedSeeds": self.history + [n + (1 << 48) for n in other]}

    def test_research_reuses_doctor_assignments_but_binds_local_configuration(self):
        self.config.update(gameSeconds=900, wallSeconds=960, javaCommand=["java", "-Dforge.benchmark.turnClock=research"])
        scheduled = load_json(LINEUP.parents[1] / "F4-E4-T1/clash-reliability-plan.json")
        plan = research_plan(self.config, self.lineup)
        self.assertEqual(plan["executionConfigDigest"], digest(self.config))
        self.assertEqual(build_schedule(plan)["slots"], build_schedule(scheduled)["slots"])
        self.lineup["decks"].reverse()
        with self.assertRaisesRegex(ValueError, "deck order"):
            research_plan(self.config, self.lineup)
        self.lineup["decks"].reverse()
        self.config["deckFiles"][scheduled["decks"][0]]["printingsDigest"] = "a" * 64
        with self.assertRaisesRegex(ValueError, "printings"):
            research_plan(self.config, self.lineup)

    def test_research_no_pruning_accepts_only_requested_property_overrides(self):
        base_props = {"FLAT_MC_PRUNING": "true", "FLAT_MC_ROLLOUTS_PER_CANDIDATE": "4", "OTHER": "1"}
        self.lineup["propertiesDigest"] = digest(base_props)
        self.config.update(gameSeconds=900, wallSeconds=960, javaCommand=["java", "-Dforge.benchmark.turnClock=scans"])

        for rollouts in (None, "4", "6"):
            props = dict(base_props, FLAT_MC_PRUNING="false")
            if rollouts == "6":
                props["FLAT_MC_ROLLOUTS_PER_CANDIDATE"] = "6"
            config = dict(self.config, propertiesDigest=digest(props))
            inspection = {"participants": [{"seat": seat, "properties": dict(props)} for seat in range(1, 5)]}
            plan = research_plan(config, self.lineup, inspection, no_pruning=True, rollouts=rollouts)
            self.assertEqual(plan["executionConfigDigest"], digest(config))

        tampered = dict(base_props, FLAT_MC_PRUNING="false", OTHER="2")
        bad_config = dict(self.config, propertiesDigest=digest(tampered))
        bad_inspection = {"participants": [{"seat": seat, "properties": dict(tampered)} for seat in range(1, 5)]}
        with self.assertRaisesRegex(ValueError, "reviewed Default properties"):
            research_plan(bad_config, self.lineup, bad_inspection, no_pruning=True)
        with self.assertRaisesRegex(ValueError, "requires --no-pruning"):
            research_plan(self.config, self.lineup, bad_inspection, no_pruning=False, rollouts="6")

    def test_alias_exclusions_preserve_distinct_schedules_and_assignment_counts(self):
        result = review(self.calibration, self.evaluation, self.config)
        self.assertEqual(len(self.history), result["priorEffectiveSeeds"])
        for plan in (self.calibration, self.evaluation):
            part = result["partitions"][plan["partition"]]
            self.assertEqual(part["planDigest"], build_schedule(plan)["planDigest"])
            self.assertEqual(part["assignedGames"], 8 * len(plan["blocks"]))

    def test_individually_valid_plans_can_leak_an_effective_seed(self):
        self.calibration["excludedSeeds"] = self.history
        self.evaluation["excludedSeeds"] = self.history
        self.evaluation["blocks"][1]["seed"] = (1 << 48) - 50
        for plan in (self.calibration, self.evaluation):
            build_schedule(plan)
        with self.assertRaisesRegex(ValueError, "share an effective"):
            review(self.calibration, self.evaluation, self.config)

    def test_missing_sibling_or_retained_history_or_private_reservation(self):
        with self.assertRaisesRegex(ValueError, "every evaluation"):
            review(dict(self.calibration, excludedSeeds=self.calibration["excludedSeeds"][:-1]),
                   self.evaluation, self.config)
        self.evaluation["excludedSeeds"].append(867)
        with self.assertRaisesRegex(ValueError, "prior reservations"):
            review(self.calibration, self.evaluation, self.config)
        self.evaluation["excludedSeeds"].pop()
        for plan in (self.calibration, self.evaluation):
            plan["excludedSeeds"].remove(234324971772893)
        with self.assertRaisesRegex(ValueError, "234324971772893 missing"):
            review(self.calibration, self.evaluation, self.config)

    def test_previous_plan_reservations_survive_even_when_no_game_ran(self):
        with tempfile.TemporaryDirectory() as tmp:
            path = Path(tmp) / "previous.json"
            prior = self.plan("development", [1], [-50])
            prior["excludedSeeds"].remove(1)
            path.write_text(json.dumps(prior))
            with self.assertRaisesRegex(ValueError, "prior reservation"):
                review(self.calibration, self.evaluation, self.config, plans=[path])

    def test_rejects_role_swaps_and_lineup_or_configuration_changes(self):
        with self.assertRaisesRegex(ValueError, "calibration H/M"):
            review(self.evaluation, self.calibration, self.config)
        for change in ({"condition": "H/H"}, {"decks": self.evaluation["decks"][::-1]},
                       {"executionConfigDigest": "b" * 64}):
            with self.subTest(change=change), self.assertRaisesRegex(ValueError, "evaluation"):
                review(self.calibration, dict(self.evaluation, **change), self.config)

    def test_rehashing_both_plans_does_not_allow_printing_or_rules_drift(self):
        for entry, key in ((next(iter(self.config["deckFiles"].values())), "printingsDigest"),
                           (self.config["buildFiles"][0], "sha256"),
                           (self.config["buildFiles"][-1], "sha256")):
            before = entry[key]
            entry[key] = "0" * 64
            for plan in (self.calibration, self.evaluation):
                plan["executionConfigDigest"] = digest(self.config)
            with self.subTest(key=key), self.assertRaisesRegex(ValueError, "registration|trees|snapshot"):
                review(self.calibration, self.evaluation, self.config)
            entry[key] = before

    def test_cli_no_report_if_truncated_trace_exposes_evaluation_alias(self):
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            for name, data in zip(("cal", "eval", "config"), (self.calibration, self.evaluation, self.config)):
                (root / name).write_text(json.dumps(data))
            trace = root / "aborted"
            command = [sys.executable, "-B", Path(__file__).with_name("split_review.py"),
                       "cal", "eval", "config", "--prior-trace", trace.name]
            for seed in (1, 61 + (1 << 48)):
                trace.write_text(json.dumps({"type": "RUN_STARTED", "seed": seed}) + "\n{")
                result = subprocess.run(command, cwd=root, capture_output=True, text=True)
                if seed == 1:
                    self.assertEqual(json.loads(result.stdout), review(self.calibration, self.evaluation, self.config))
                else:
                    self.assertEqual(2, result.returncode)
                    self.assertEqual("", result.stdout)
                    self.assertIn("missing from excludedSeeds", result.stderr)
