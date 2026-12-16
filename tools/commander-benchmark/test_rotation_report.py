from copy import deepcopy
import json
from pathlib import Path
import tempfile
import unittest

from rotation_report import summarize
from schedule import digest
from test_schedule import pod_plan


class RotationReportTest(unittest.TestCase):
    def setUp(self):
        work = tempfile.TemporaryDirectory()
        self.addCleanup(work.cleanup)
        self.runs = Path(work.name)
        self.plan = pod_plan()
        self.plan["blocks"][0]["opponentOrder"] = 2  # A C B D
        participants = []
        for seat, names in enumerate((["Doctor", "Partner"], ["Dragon"], ["Dragon"], ["Elf"]), 1):
            deck = {"Commander": [{"name": name, "count": 1} for name in names],
                    "Main": [{"name": "Forest", "count": seat}]}
            participants.append({"seat": seat, "deck": deck})
        self.plan["decks"] = [digest(p["deck"]) for p in participants]
        self.inspection = {"participants": participants[::-1]}
        self.root = self.runs / digest(self.plan)
        self.root.mkdir()

    def record(self, key, start, winner, status="NORMAL"):
        folder = self.root / key
        folder.mkdir(parents=True)
        result = dict(id=key, startingSeat=start, winnerSeat=winner, status=status,
                      outcome="WIN" if winner else "DRAW" if status == "NORMAL" else None)
        (folder / "attempt.json").write_text(json.dumps(dict(
            version="COMMANDER_ATTEMPT_V1", planDigest=digest(self.plan), result=result)))

    def test_rotations_preserve_partners_and_distinguish_lists_with_the_same_commander(self):
        self.record("0/0/control", 2, 2)  # C
        self.record("0/1/control", 2, 4)  # A starts, B wins
        self.record("0/2/control", 4, 3)  # C starts, A wins
        self.record("0/3/control", 3, None, "TIMEOUT")  # D starts
        self.record("0/1/candidate", 2, None)  # A starts, draw
        report = summarize(self.plan, self.runs, self.inspection)
        self.assertEqual(report["decks"]["A"]["commanders"], ["Doctor", "Partner"])
        control = report["arms"]["control"]
        self.assertEqual([g["winningDeck"] for g in control["games"]], ["C", "B", "A", None])
        self.assertEqual(control["games"][1]["seats"], ["D", "A", "C", "B"])
        self.assertEqual(control["byDeck"]["C"], dict(starts=2, wins=1, winsWhenStarting=1,
                                                     unknownWhenStarting=0))
        self.assertEqual(control["byDeck"]["D"]["unknownWhenStarting"], 1)
        self.assertEqual((control["verifiedGames"], control["draws"]), (3, 0))
        candidate = report["arms"]["candidate"]
        self.assertEqual((candidate["draws"], candidate["unknownStarts"]), (1, 3))
        self.assertEqual(candidate["statuses"], {"NORMAL": 1, "MISSING_RECEIPT": 3})
        self.assertEqual(candidate["byDeck"]["A"]["wins"], 0)

    def test_incomplete_duplicate_or_changed_inspection_cannot_relabel_outcomes(self):
        self.record("0/0/control", 1, 4)
        rows = self.inspection["participants"]
        changed = deepcopy(rows)
        changed[0]["deck"]["Main"][0]["count"] += 1
        for bad in (rows[:-1], rows[:-1] + rows[:1], changed):
            with self.subTest(rows=bad), self.assertRaises(ValueError):
                summarize(self.plan, self.runs, {"participants": bad})

    def test_contradictory_timeout_cannot_supply_a_winner(self):
        self.record("0/2/candidate", 2, 4, "TIMEOUT")
        with self.assertRaisesRegex(ValueError, "disagree"):
            summarize(self.plan, self.runs, self.inspection)
