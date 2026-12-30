import io
import json
import unittest
from unittest.mock import patch
from pathlib import Path

from research_depth import write_game
from research_report import MS, paired_report, report, timing_summary, worker_waits
from progress_report import read_progress
from schedule import build_schedule, digest, load_json
from test_run_slot import PEER, SlotFixture


def search(ms, mode="MAIN", interrupted=False):
    return dict(mode=mode, seat=1, turn=4, turnClock={"elapsedNanos": ms * MS},
                decided=not interrupted, reason="deadline" if interrupted else "override",
                comparison="INTERRUPTED" if interrupted else "PAIRED",
                evidence=dict(truncated=False, attempts=[
                    dict(scored=True, candidate=i, round=0, nanos=100, work=dict(startOffsetNanos=i * 200 + 5,
                         copiedChoices=[dict(elapsedNanos=30, workerTimeouts=i)])) for i in range(2)]))


def observed(*calls):
    return 1, dict(calls=calls, priorityTimings=[], availabilityBySeat={
        1: dict(prioritySkips={}, selections={}, plays={}),
        2: dict(prioritySkips={"LAND_PAUSED": 1}, selections={}, plays={})})


class ThresholdTest(unittest.TestCase):
    def test_turn_resets_between_games_and_extension_doubles_at_end_step(self):
        result = timing_summary([observed(search(1500), search(2500)), observed(search(4001, "END_STEP"))])
        self.assertEqual(result["activeSeatTurnNanos"]["observed"], 2)
        self.assertEqual(result["thresholds"][1], dict(baseMs=1500, extendedMs=3000, turnMs=4000,
                         callsPastBase=2, callsPastExtension=0, firstPairsPastExtension=0,
                         activeSeatTurnsPastBudget=1))
        self.assertEqual(result["pauseSkips"], 0)

    def test_scored_and_unscored_worker_timeouts_are_local_to_their_attempt(self):
        calls = [search(2400), search(2900)]
        calls[1]["evidence"]["attempts"][1]["scored"] = False
        observation = observed(*calls)
        result = timing_summary([observation])
        self.assertEqual(result["attemptsWithWorkerTimeout"], 2)
        self.assertEqual(result["scoredAttemptsWithWorkerTimeout"], 1)
        self.assertEqual(result["firstPairNanos"]["observed"], 1)
        self.assertEqual([(w["call"], w["candidate"], w["scored"]) for w in worker_waits(observation[1])],
                         [(1, 1, True), (2, 1, False)])

    def test_interruption_can_have_a_pair_without_returning_a_recommendation(self):
        result = timing_summary([observed(search(3100, interrupted=True))])
        self.assertEqual(result["firstPairNanos"]["maximum"], 305)
        self.assertEqual(result["searchNanos"]["observed"], 1)
        self.assertEqual(result["recommendationNanos"]["observed"], 0)
        self.assertEqual(result["copiedWorkerTimeouts"], 1)
        self.assertEqual(result["thresholds"][1]["callsPastExtension"], 1)


# Drive the real supervisor, receipt verifier and reader with a deterministic passing AI.
PROGRESS = """
    row["nativeMatchNanos"] = 1000000
    with path.with_name("progress.jsonl").open("x") as progress:
        for turn in (1, 0):
            entries = []
            for a in activity:
                samples = [] if turn else [dict(elapsedNanos=7000, timeoutSeconds=90 if a["seat"]==int(mc) else 5)]
                entries.append(dict(a, priorityCalls=len(samples), priorityTimings=samples, pickerCalls=[],
                               availability=dict(prioritySkips={} if turn else {"EMPTY":1},attackSkips={},returns=[])))
            print(json.dumps(dict(version="COMMANDER_PROGRESS_V13", clockPolicy="research", planDigest=plan,
                       id=slot, kind="TURN_BEGAN" if turn else "MATCH_END", turn=turn, seat=turn,
                       elapsedNanos=100 if turn else row["nativeMatchNanos"], priorWriteNanos=0,
                       activity=entries)), file=progress)
"""


class ResearchRunTest(SlotFixture):
    def configure_research(self, *, matched=False, wrong_clock=False, scans=False):
        matched = matched or scans
        peer = PEER.replace("sys.argv[1:]", "sys.argv[3:]").replace("    print(json.dumps(row), file=stream)",
                           PROGRESS + "    print(json.dumps(row), file=stream)")
        if matched:
            peer = peer.replace("path = pathlib.Path(path)", "focal = int(files.pop())\npath = pathlib.Path(path)")
            peer = peer.replace("assigned['version'] = 'COMMANDER_CHILD_V3'",
                                """assigned['version'] = 'COMMANDER_CHILD_V4'
        for p in participants:
            p['prioritySeconds'] = 90 if p['seat'] == focal else 5""")
            if wrong_clock:
                peer = peer.replace("p['seat'] == focal", "p['seat'] == int(mc)")
            peer = peer.replace('a["seat"]==int(mc)', 'a["seat"]==focal').replace(
                'version="COMMANDER_PROGRESS_V13", clockPolicy="research"',
                'version="COMMANDER_PROGRESS_V16", clockPolicy="matched", focalSeat=focal')
        if scans:
            profile = {"FLAT_MC_DISCOVERY": "true", "FLAT_MC_EXTRA_CANDIDATES": "3"}
            peer = peer.replace("{'test':'value'}", repr(profile)).replace(
                '{"EMPTY":1}', '{"MAIN_SINGLE":1} if a["seat"] == int(mc) else {"EMPTY":1}')
            peer = peer.replace('version="COMMANDER_PROGRESS_V16", clockPolicy="matched"',
                                'version="COMMANDER_PROGRESS_V17", clockPolicy="scans"')
            peer = peer.replace("dict(a, priorityCalls=", """dict(a, mainScans=(
                               dict(entries=1, earlyCap=1, unvisited=2, belowWidth=1, extrasSpace=1, both=1)
                               if not turn and a["seat"] == int(mc) else {}), priorityCalls=""")
        with patch("test_run_slot.PEER", peer):
            self.configure("pinned" if matched else "v2-normal")
        path = self.work / "config.json"
        config = load_json(path)
        if scans:
            config["propertiesDigest"] = digest(profile)
        config["javaCommand"][3:3] = ["-Dforge.benchmark.turnClock=research", "-Duser.home=/isolated"]
        if matched:
            config["version"] = "COMMANDER_DEV_EXECUTION_V2"
            config["javaCommand"][3] = "-Dforge.benchmark.turnClock=" + ("scans" if scans else "matched")
            for entry in config["deckFiles"].values():
                entry["printingsDigest"] = digest({"Commander": [
                    {"request": Path(entry["path"]).name + "|M10|[1]", "artIndex": 1, "count": 1}]})
        config.update(gameSeconds=900, wallSeconds=960)
        path.write_text(json.dumps(config))
        self.plan["executionConfigDigest"] = digest(config)
        (self.work / "plan.json").write_text(json.dumps(self.plan))

    def test_pair_keeps_missing_controls_and_matches_the_actual_focal_seat(self):
        self.configure_research()
        self.assertEqual(self.run_attempt("0/1/candidate").returncode, 0)
        entry = (self.work, self.work, "0/1")
        pending = paired_report([entry])
        self.assertEqual(pending["verifiedPairs"], 0)
        pair, = pending["pairs"]
        self.assertIsNone(pair["sameStart"])
        self.assertEqual(pair["control"]["status"], "MISSING_RECEIPT")
        self.assertEqual(pair["control"]["focalOutcome"], "unknown")
        self.assertEqual(pair["candidate"]["focalOutcome"], "win")
        self.assertEqual(self.run_attempt("0/1/control").returncode, 0)
        result = paired_report([entry, (self.work, self.work, "0/0")])
        self.assertEqual((result["blocks"], result["assignedPairs"], result["verifiedPairs"]), (1, 2, 1))
        complete = result["pairs"][0]
        self.assertTrue(complete["sameStart"])
        self.assertEqual(complete["control"]["focalOutcome"], "win")
        self.assertEqual(complete["control"]["focalPriorityNanos"]["observed"], 1)
        self.assertEqual(complete["control"]["opponentPriorityNanos"]["observed"], 3)
        self.assertEqual(complete["candidate"]["focalPriorityNanos"]["observed"], 1)
        self.assertNotIn("timing", complete["control"])
        with self.assertRaisesRegex(ValueError, "distinct"):
            paired_report([entry, entry])

    def test_report_counts_only_verified_games_and_refuses_duplicate_assignment(self):
        self.configure_research()
        run = self.run_attempt()
        self.assertEqual(run.returncode, 0, run.stderr)
        entry = (self.work, "0/0/candidate")
        result = report([entry, (self.work, "0/1/candidate")])
        self.assertEqual(result["statuses"], {"NORMAL": 1, "MISSING_RECEIPT": 1})
        self.assertEqual(result["verifiedGames"], 1)
        self.assertEqual(result["verifiedTiming"]["priorityNanosByCeilingSeconds"]["5"]["observed"], 3)
        self.assertEqual(result["verifiedTiming"]["prioritySkips"], {"EMPTY": 1})
        with self.assertRaisesRegex(ValueError, "distinct"):
            report([entry, entry])
        second = (self.work, "0/1/candidate")
        self.assertEqual(self.run_attempt(second[1]).returncode, 0)
        self.assertEqual(report([entry, second])["verifiedGames"], 2)
        receipt = self.work / "runs" / digest(self.plan) / second[1] / "attempt.json"
        data = load_json(receipt)
        data["process"]["host"]["affinityCpuCount"] += 1
        receipt.write_text(json.dumps(data))
        with self.assertRaisesRegex(ValueError, "host limits"):
            report([entry, second])

    def test_control_clock_must_be_registered_before_release(self):
        self.configure_research(matched=True, wrong_clock=True)
        run = self.run_attempt("0/2/control")
        self.assertEqual(json.loads(run.stdout)["result"]["status"], "INVALID_EVIDENCE")
        self.assertFalse((self.work / "runs" / digest(self.plan) / "0/2/control/go").exists())

    def test_matched_clock_tracks_focal_seat_on_both_arms_and_rejects_progress_drift(self):
        self.configure_research(matched=True)
        entry = (self.work, self.work, "0/2")
        for arm in ("control", "candidate"):
            run = self.run_attempt("0/2/" + arm)
            self.assertEqual(run.returncode, 0, run.stderr)
            result = paired_report([entry])
            self.assertEqual(result["contrast"], "POLICY_EQUAL_CEILINGS")
            self.assertEqual(result["verifiedPairs"], int(arm == "candidate"))
            self.assertEqual(result["focalPrioritySeconds"], {"control": 90, "candidate": 90})
            self.assertEqual(result["pairs"][0][arm]["focalSeat"], 3)
            work = self.work / "runs" / digest(self.plan) / "0/2" / arm
            self.assertIn(f"-Duser.home={work / 'home'}", load_json(work / "assignment.json")["command"])
        path = self.work / "runs" / digest(self.plan) / "0/2/control/progress.jsonl"
        original = path.read_text()
        slot = next(s for s in build_schedule(self.plan)["slots"] if s["id"] == "0/2/control")
        path.write_text(original.splitlines(keepends=True)[0] + '{"partial"')
        prefix = read_progress(path, digest(self.plan), slot, 1)
        self.assertFalse(prefix["finalSearchVerified"])
        self.assertEqual(prefix["pickerTiming"]["priorityTimings"], [])
        self.assertGreater(prefix["partialTailBytes"], 0)
        for before, after in (('"focalSeat": 3', '"focalSeat": 1'),
                              ('"timeoutSeconds": 90', '"timeoutSeconds": 5'),
                              ('"timeoutSeconds": 5', '"timeoutSeconds": 90')):
            path.write_text(original.replace(before, after, 1))
            with self.assertRaisesRegex(ValueError, "focal seat|ceiling"):
                paired_report([entry])

    def test_scan_pair_keeps_controls_undefined_and_rejects_inconsistent_seat_evidence(self):
        self.configure_research(scans=True)
        for arm in ("candidate", "control"):
            run = self.run_attempt("0/3/" + arm)
            self.assertEqual(run.returncode, 0, run.stderr)
        entry = (self.work, self.work, "0/3")
        pair, = paired_report([entry])["pairs"]
        self.assertTrue(pair["verified"])
        self.assertEqual(pair["candidate"]["scanScope"], "GAME")
        focal = pair["candidate"]["mainScansBySeat"][4]
        self.assertEqual(focal["earlyStopFraction"], 1)
        self.assertEqual(focal["counts"]["unvisited"], 2)
        self.assertEqual(focal["capacityFractions"]["both"], 1)
        for counts in pair["control"]["mainScansBySeat"].values():
            self.assertIsNone(counts["earlyStopFraction"])
        path = self.work / "runs" / digest(self.plan) / "0/3/candidate/progress.jsonl"
        lines = path.read_text().splitlines()
        slot = next(s for s in build_schedule(self.plan)["slots"] if s["id"] == "0/3/candidate")
        interval = dict(json.loads(lines[1]), kind="TURN_BEGAN", turn=2, seat=2)
        path.write_text(lines[0] + "\n" + json.dumps(interval) + '\n{"partial"')
        with self.assertRaisesRegex(ValueError, "missing registered MAIN scan profile"):
            read_progress(path, digest(self.plan), slot, 1)
        prefix = read_progress(path, digest(self.plan), slot, 1, discovery=True)
        self.assertFalse(prefix["finalSearchVerified"])
        self.assertGreater(prefix["partialTailBytes"], 0)
        self.assertEqual(prefix["mainScansBySeat"][4], focal)
        for missing in ({}, dict(entries=1, empty=1)):
            final = json.loads(lines[1])
            final["activity"][3]["mainScans"] = missing
            path.write_text(lines[0] + "\n" + json.dumps(final) + "\n")
            with self.assertRaisesRegex(ValueError, "missing MAIN scan"):
                paired_report([entry])
        for changes in (dict(entries=2), dict(unvisited=0), dict(expired=1), dict(both=True),
                        dict(both=2), dict(both=0), dict(unknownCapacity=1), dict(invented=1)):
            with self.subTest(changes=changes):
                final = json.loads(lines[1])
                final["activity"][3]["mainScans"].update(changes)
                path.write_text(lines[0] + "\n" + json.dumps(final) + "\n")
                with self.assertRaisesRegex(ValueError, "MAIN scan"):
                    paired_report([entry])
        final = json.loads(lines[1])
        final["activity"][0]["mainScans"] = final["activity"][3]["mainScans"]
        path.write_text(lines[0] + "\n" + json.dumps(final) + "\n")
        with self.assertRaisesRegex(ValueError, "seat activity"):
            paired_report([entry])
        del final["activity"][0]["mainScans"]
        path.write_text(lines[0] + "\n" + json.dumps(final) + "\n")
        with self.assertRaisesRegex(ValueError, "activity fields"):
            paired_report([entry])

    def test_depth_export_distinguishes_a_missing_game_from_zero_picker_calls(self):
        self.configure_research(matched=True)
        self.assertEqual(self.run_attempt("0/2/candidate").returncode, 0)
        output = io.StringIO()
        with self.assertRaisesRegex(ValueError, "verified matched candidate"):
            write_game(self.work, "0/3", output)
        self.assertEqual(output.getvalue(), "")
        write_game(self.work, "0/2", output)
        self.assertEqual(len(output.getvalue().splitlines()), 1)
        self.assertIn("firstFullRoundNanos", output.getvalue())
