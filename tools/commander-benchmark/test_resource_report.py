import json
from pathlib import Path
import tempfile
import unittest

from resource_report import summarize
from schedule import digest
from test_schedule import pod_plan


class ResourceReportTest(unittest.TestCase):
    def setUp(self):
        self.plan = pod_plan()
        temp = tempfile.TemporaryDirectory()
        self.addCleanup(temp.cleanup)
        self.runs = Path(temp.name)

    def receipt(self, slot, status, **changes):
        path = self.runs / digest(self.plan) / slot / "attempt.json"
        path.parent.mkdir(parents=True, exist_ok=True)
        row = {"version": "COMMANDER_ATTEMPT_V1", "planDigest": digest(self.plan),
               "result": {"id": slot, "status": status, "winnerSeat": None,
                          "outcome": "DRAW" if status == "NORMAL" else None, "startingSeat": None}}
        if status != "SUPERVISOR_FAILURE":
            row["process"] = dict({"version": "COMMANDER_PROCESS_V1", "host": {"affinityCpuCount": 3},
                                   "exitCode": 0, "gameTimeout": False, "wallTimeout": False,
                                   "launchToReapSeconds": 20, "launchToGameSeconds": 4,
                                   "userCpuSeconds": 22, "systemCpuSeconds": 2,
                                   "largestChildMaxRssKiB": 870400}, **changes)
        path.write_text(json.dumps(row))

    def test_timeout_cost_is_spent_but_does_not_supply_a_natural_duration(self):
        self.receipt("0/0/control", "NORMAL")
        self.receipt("0/1/control", "TIMEOUT", launchToReapSeconds=94, gameTimeout=True,
                     exitCode=-9, largestChildMaxRssKiB=None)
        self.receipt("0/2/control", "SUPERVISOR_FAILURE")
        self.receipt("0/0/candidate", "TIMEOUT", launchToGameSeconds=None, wallTimeout=True, exitCode=-9)
        arms = summarize(self.plan, self.runs)["arms"]
        arm = arms["control"]
        self.assertEqual(arm["completionRate"], .25)
        self.assertEqual(arm["withoutProcessEvidence"], 2)
        self.assertEqual(arm["statuses"], dict(NORMAL=1, TIMEOUT=1, SUPERVISOR_FAILURE=1, MISSING_RECEIPT=1))
        host, = arm["byHostView"]
        self.assertEqual(host["totalLaunchToReapSeconds"], 114)
        self.assertEqual(host["totalChildCpuSeconds"], 48)
        self.assertEqual(host["launchToReapSeconds"]["median"], 57)
        self.assertEqual(host["launchToReapSeconds"]["p95"], 94)
        self.assertEqual(host["normalReleaseToReapSeconds"]["p95"], 16)
        self.assertEqual(host["largestChildMaxRssKiB"]["observed"], 1)
        self.assertEqual(host["timeoutClocks"], {"game": 1})
        for field in ("slotPreparationSeconds", "supervisorCleanupSeconds", "nativeMatchSeconds"):
            self.assertIsNone(host[field]["median"])
        expired, = arms["candidate"]["byHostView"]
        self.assertEqual(expired["timeoutClocks"], {"wall": 1})
        self.assertIsNone(expired["normalLaunchToReapSeconds"]["p95"])
        self.assertIsNone(expired["launchToGameSeconds"]["median"])

    def test_changed_and_unobserved_quotas_are_separate_and_abandonment_has_precedence(self):
        self.receipt("0/0/control", "NORMAL")
        self.receipt("0/1/control", "NORMAL", host={"affinityCpuCount": 3, "cgroupV2Limits": [
            {"cpu.max": "200000 100000", "memory.max": "max"}]})
        self.receipt("0/2/control", "EVALUATION_ABANDONED", host=None, exitCode=86, gameTimeout=True)
        arms = summarize(self.plan, self.runs)["arms"]
        views = arms["control"]["byHostView"]
        self.assertEqual([v["observedProcesses"] for v in views], [1, 1, 1])
        self.assertEqual(views[2]["statuses"], {"EVALUATION_ABANDONED": 1})
        self.assertEqual(views[2]["timeoutClocks"], {"game": 1})
        self.assertNotIn("TIMEOUT", arms["control"]["statuses"])
        self.assertEqual(arms["candidate"]["byHostView"], [])

    def test_invalid_process_evidence_cannot_contribute_to_costs(self):
        for change in (dict(launchToGameSeconds=21), dict(launchToReapSeconds=float("nan")),
                       dict(gameTimeout=True), dict(userCpuSeconds=True), dict(exitCode=-9),
                       dict(largestChildMaxRssKiB=-1), dict(nativeMatchNanos=True),
                       dict(slotPreparationSeconds=-1), dict(supervisorCleanupSeconds=17),
                       dict(supervisorCleanupSeconds=1, nativeMatchNanos=16_000_000_000)):
            with self.subTest(change=change), self.assertRaises(ValueError):
                self.receipt("0/0/control", "NORMAL", **change)
                summarize(self.plan, self.runs)
