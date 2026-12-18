"""Exercise service loss on this Linux host and emit a shareable result."""
import argparse
import json
from pathlib import Path
import platform
import sys
import unittest

from runtime_inputs import file_hash
from test_run_slot import SlotTest


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--campaign", action="store_true", help="also interrupt and resume a managed campaign")
    args = parser.parse_args()
    sources = ("qualify_service", "test_run_slot", "test_schedule", "service_scope", "run_slot",
               "process_boundary", "schedule", "report", "resource_report", "runtime_inputs")
    if args.campaign:
        sources += ("campaign",)
    version = "COMMANDER_CAMPAIGN_SERVICE_CHECK_V1" if args.campaign else "COMMANDER_SERVICE_CHECK_V1"
    proof = {"version": version, "kernel": platform.release(),
             "architecture": platform.machine(), "python": platform.python_version(),
             "sources": {name: file_hash(Path(__file__).with_name(name + ".py")) for name in sources}}
    case = SlotTest("test_real_service_manager_cleans_detached_game_and_restart_publishes_unknown")
    cases = [case]
    if args.campaign:
        cases.append(SlotTest("test_real_campaign_service_recovers_and_advances_once_in_fresh_unit"))
    result = unittest.TestSuite(cases).run(unittest.TestResult())
    proof["userManager"] = getattr(case, "manager_version", None)
    if not result.wasSuccessful() or result.testsRun != len(cases):
        for _, trace in result.errors + result.failures:
            print(trace, file=sys.stderr)
        proof.update(status="FAILED", reason="See the test diagnostics on stderr")
        code = 1
    elif result.skipped:
        proof.update(status="BLOCKED", reason=result.skipped[0][1])
        code = 2
    else:
        proof.update(status="PASSED", checks=["LIVE_DETACHED_DESCENDANT", "CONCURRENT_LAUNCH_REFUSED",
                                              "EXIT_VERIFIED", "UNKNOWN_OUTCOME_PRESERVED",
                                              "RETRY_REFUSED", "SAME_PLAN_CONTINUED"])
        if args.campaign:
            proof["checks"].extend(["CAMPAIGN_CONTROLLER_LOST", "FRESH_UNIT_RECOVERY",
                                    "TWO_VERIFIED_RECEIPTS", "NEXT_SLOT_ADVANCED_ONCE"])
        code = 0
    print("Service recovery check", proof["status"], proof.get("reason", ""), file=sys.stderr)
    print(json.dumps(proof, indent=2))
    return code


if __name__ == "__main__":
    sys.exit(main())
