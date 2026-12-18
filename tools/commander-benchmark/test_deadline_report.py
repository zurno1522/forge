import json
from pathlib import Path
import tempfile
import unittest

from deadline_report import summarize
from schedule import digest
from test_schedule import pod_plan


class DeadlineReportTest(unittest.TestCase):
    def setUp(self):
        temp = tempfile.TemporaryDirectory()
        self.addCleanup(temp.cleanup)
        self.runs = Path(temp.name)
        self.config = {"wallSeconds": 120, "gameSeconds": 90}
        self.plan = dict(pod_plan(), executionConfigDigest=digest(self.config))
        self.freeze_config()

    def freeze_config(self):
        self.base = self.runs / digest(self.plan)
        self.base.mkdir()
        (self.base / "config.json").write_text(json.dumps(self.config))

    def record(self, key, status="NORMAL", release=15, elapsed=70, clock=None, cleanup=0):
        path = self.base / key / "attempt.json"
        path.parent.mkdir(parents=True, exist_ok=True)
        result = {"id": key, "status": status, "startingSeat": None,
                  "winnerSeat": None, "outcome": "DRAW" if status == "NORMAL" else None}
        receipt = {"version": "COMMANDER_ATTEMPT_V1", "planDigest": digest(self.plan), "result": result}
        if status != "SUPERVISOR_FAILURE":
            receipt["process"] = {
                "version": "COMMANDER_PROCESS_V1", "exitCode": 86 if status == "EVALUATION_ABANDONED" else 0,
                "wallTimeout": clock == "wall", "gameTimeout": clock == "game",
                "launchToGameSeconds": release, "launchToReapSeconds": elapsed,
                "supervisorCleanupSeconds": cleanup, "systemCpuSeconds": 1, "userCpuSeconds": 10,
                "largestChildMaxRssKiB": None,
            }
        path.write_text(json.dumps(receipt))

    def test_equal_arm_completion_can_hide_different_lost_pairs(self):
        for i in range(4):
            self.record(f"0/{i}/control")
            self.record(f"0/{i}/candidate")
        self.record("0/0/candidate", "TIMEOUT", elapsed=105, clock="game")
        self.record("0/1/control", "TIMEOUT", release=40, elapsed=121, clock="wall", cleanup=1)
        report = summarize(self.plan, self.runs)
        self.assertEqual(report["completion"], dict(assignedPairs=4, both=2, controlOnly=1, candidateOnly=1, neither=0))
        self.assertEqual(report["arms"]["candidate"]["timeoutsByDeadline"], {"GAME": 1})
        self.assertEqual(report["arms"]["control"]["timeoutsByDeadline"], {"WALL_AFTER_RELEASE": 1})
        self.assertEqual(report["pairs"][1]["control"]["gameWindowSeconds"], 80)
        self.assertEqual(report["arms"]["control"]["shortenedWindows"], 1)
        self.assertEqual(report["arms"]["candidate"]["shortenedWindows"], 0)

    def test_partial_rotations_do_not_pair_opposite_arms_across_seeds(self):
        self.plan["blocks"].append({"seed": 20, "opponentOrder": 1, "candidateFirst": False})
        self.freeze_config()
        self.record("0/0/control", release=45)
        self.record("1/0/candidate")
        report = summarize(self.plan, self.runs)
        self.assertEqual(report["completion"], dict(assignedPairs=8, both=0, controlOnly=1, candidateOnly=1, neither=6))
        self.assertEqual(report["pairs"][0]["control"]["gameWindowSeconds"], 75)
        self.assertEqual(report["arms"]["control"]["shortenedWindows"], 1)
        self.assertEqual(report["arms"]["control"]["timeoutsByDeadline"], {})

    def test_missing_receipts_and_unreleased_games_never_supply_a_window(self):
        self.record("0/0/control", "TIMEOUT", release=None, elapsed=120, clock="wall")
        self.record("0/1/control", "SUPERVISOR_FAILURE")
        self.record("0/2/control", "EVALUATION_ABANDONED", elapsed=105, clock="game")
        self.record("0/3/control", "TIMEOUT", release=30, elapsed=120, clock="wall")
        report = summarize(self.plan, self.runs)
        self.assertEqual(report["completion"]["neither"], 4)
        arm = report["arms"]["control"]
        self.assertEqual(arm["observedReleases"], 2)
        self.assertEqual(arm["shortenedWindows"], 0)
        self.assertEqual(arm["timeoutsByDeadline"], {"WALL_BEFORE_RELEASE": 1, "WALL_AFTER_RELEASE": 1})
        self.assertEqual(report["pairs"][2]["control"]["deadlineObserved"], "GAME")
        self.assertEqual(report["arms"]["candidate"]["statuses"], {"MISSING_RECEIPT": 4})
        self.assertEqual([p["control"]["gameWindowSeconds"] for p in report["pairs"]], [None, None, 90, 90])

    def test_inconsistent_limits_or_cleanup_cannot_explain_a_timeout(self):
        for release, elapsed, clock, cleanup in ((31, 121, "game", 0), (29, 120, "wall", 0),
                                                  (20, 110, "game", 1), (120, 121, "wall", 0)):
            with self.subTest(release=release), self.assertRaises(ValueError):
                self.record("0/0/candidate", "TIMEOUT", release, elapsed, clock, cleanup)
                summarize(self.plan, self.runs)
        self.record("0/0/candidate")
        (self.base / "config.json").write_text(json.dumps(dict(self.config, gameSeconds=95)))
        with self.assertRaisesRegex(ValueError, "configuration"):
            summarize(self.plan, self.runs)
