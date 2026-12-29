"""Review a matched development replay. Keep both outcomes and all observed returns separate."""
import argparse
from collections import Counter
import json
from pathlib import Path

from prepare_budget_trial import OPTION, TURN_OPTION, home_argument, trial_digest
from progress_report import summarize
from report import parent_attempts
from runtime_inputs import file_hash
from schedule import build_schedule, digest, load_json
from split_review import LINEUP, check_lineup


def common_inputs(config, inspection, ms):
    """Remove only the declared treatment and its per-process paths."""
    args = config["javaCommand"]
    if (any(x.startswith(TURN_OPTION) for x in args)
            or [x for x in args if x.startswith(OPTION)] != [f"{OPTION}={ms}"]
            or [x for x in args if x.startswith("-Dforge.benchmark.turnClock")] != [
                "-Dforge.benchmark.turnClock=operations"]):
        raise ValueError("unexpected trial command")
    home_argument(args)
    files = config["buildFiles"]
    records = [x for x in files if Path(x["path"]).name == "inspection.json"]
    if len(records) != 1 or records[0]["sha256"] != file_hash(inspection):
        raise ValueError("inspection differs from frozen trial")
    return dict(config, javaCommand=[x for x in args if not x.startswith((OPTION, "-Duser.home="))],
                buildFiles=[x for x in files if x not in records], propertiesDigest=None)


def outcomes(calls):
    paired = [c for c in calls if c["comparison"] in ("PAIRED", "PRUNED_PAIR")]
    later = [c for c in calls if c["turnClock"]["remainingNanos"] < c["turnClock"]["turnBudgetNanos"]]
    return dict(returns=len(calls), attempts=sum(c["rollouts"] for c in calls),
                reasons=Counter(c["reason"] for c in calls), gates=Counter(c["gate"] for c in calls),
                paired=len(paired), pairedRounds=Counter(c["pairedRounds"] for c in paired),
                pairedReasons=Counter(c["reason"] for c in paired),
                laterCalls=len(later), laterComparisons=Counter(c["comparison"] for c in later),
                laterRoutes=Counter(c["disposition"]["route"] for c in later))


def record_home(homes, config):
    """Resolve relative JVM homes from the child's cwd, including existing symlinks."""
    path = home_argument(config["javaCommand"]).partition("=")[2]
    home = (Path(config["workingDirectory"]) / path).resolve()
    if any(home == other or (home.exists() and other.exists() and home.samefile(other))
           for other in homes):
        raise ValueError("trial replay reused a home")
    homes.add(home)


def compare(root, key):
    result = {}
    base = None
    homes = set()
    for ms in ("450", "750"):
        arm = root / ms
        plan = load_json(arm / "plan.json")
        schedule = build_schedule(plan)
        slot, = [s for s in schedule["slots"] if s["id"] == key]
        if plan["partition"] != "development" or slot["arm"] != "candidate":
            raise ValueError("expected a development candidate")
        runs = arm / "runs"
        config = load_json(runs / digest(plan) / "config.json")
        record = arm / "inspection.json"
        inspection = load_json(record)
        common = common_inputs(config, record, ms)
        record_home(homes, config)
        if base is None:
            if (check_lineup(config, load_json(LINEUP)) != plan["decks"]
                    or (config["gameSeconds"], config["wallSeconds"]) != (180, 240)):
                raise ValueError("expected the reviewed Doctor runtime")
            base = (common, schedule["slots"])
            original = inspection
            profile = config["propertiesDigest"]
        if (common, schedule["slots"]) != base:
            raise ValueError("different runtime or assignment in paired trial")
        if trial_digest(original, inspection, profile, ms) != config["propertiesDigest"]:
            raise ValueError("registration profile differs from inspection")
        game, = [g for g in summarize(plan, runs)["games"] if g["id"] == key]
        receipt = parent_attempts(schedule, runs)[key]
        p = game["progress"]
        if game["status"] not in ("NORMAL", "TIMEOUT") or not p or not p["lastSnapshot"]:
            raise ValueError("missing trial evidence")
        if game["status"] == "NORMAL" and not p["finalSearchVerified"]:
            raise ValueError("unverified terminal progress")
        t = p["pickerTiming"]
        calls = t["calls"]
        fields = ("turn", "seat", "requestedNanos", "budgetNanos", "limitNanos", "turnClock", "rollouts",
                  "comparison", "pairedRounds", "gate", "reason", "disposition")
        result[ms] = dict(planDigest=digest(plan), progressSha256=p["progressSha256"],
                          childSha256=receipt["childSha256"], partialTailBytes=p["partialTailBytes"],
                          propertiesDigest=config["propertiesDigest"], result=receipt["result"],
                          nativeMatchNanos=receipt["process"].get("nativeMatchNanos"),
                          turnsObserved=p["turnsObserved"], finalSearchVerified=p["finalSearchVerified"],
                          totals=outcomes(calls), comparisons=t["comparisons"], clock=t["turnClock"],
                          availability=t["availabilityBySeat"][slot["focalSeat"]],
                          calls=[dict({k: c[k] for k in fields}, candidates=c["evidence"]["candidates"],
                                      stops=[a["work"]["stopSite"] for a in c["evidence"]["attempts"]
                                             if a["work"]["stopSite"]])
                                 for c in calls])
    return dict(slot=slot, classPathDigest=digest([jar["sha256"] for jar in common["classPath"]]),
                gameSeconds=common["gameSeconds"], wallSeconds=common["wallSeconds"], arms=result)


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("root", type=Path)
    parser.add_argument("slot")
    args = parser.parse_args()
    print(json.dumps(compare(args.root, args.slot), indent=2))
