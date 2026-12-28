"""ST73m. Read-only check of the two prepared V11 development builds."""
import argparse
import json
from pathlib import Path
from zipfile import ZipFile

from outside import HERE, load_json
from run_slot import checked_config
from runtime_inputs import verify_inputs
from schedule import build_schedule, digest
from split_review import check_lineup, LINEUP

MODULES = {"forge-game.jar": "forge/game", "forge-ai.jar": "forge/ai",
           "forge-gui-desktop.jar": "forge/view"}


def check_module(original, captured, stock, marked, package, *, waits=False):
    """Every replacement must come from the compiled adapter, including nested classes."""
    def files(root):
        return {p.relative_to(root).as_posix(): p.read_bytes()
                for p in (root / package).rglob("*.class")}

    baseline, replacements = files(stock), files(marked)
    additions = {"forge/view/TurnCapture.class", "forge/view/TurnCapture$Edge.class"} if package == "forge/view" else set()
    if waits and package == "forge/view":
        additions.update({"forge/view/WaitCapture.class", "forge/view/WaitCapture$Priority.class",
                          "forge/view/WaitCapture$Evaluation.class"})
    if not baseline or replacements.keys() != baseline.keys() | additions:
        raise ValueError("incomplete recompile")
    with ZipFile(original) as a, ZipFile(captured) as b:
        old, new = set(a.namelist()), set(b.namelist())
        if len(old) != len(a.namelist()) or len(new) != len(b.namelist()):
            raise ValueError("duplicate jar member")
        if any(name not in old or a.read(name) != data for name, data in baseline.items()):
            raise ValueError("original bytecode differs from clean recompile")
        if new != old | replacements.keys():
            raise ValueError("unexpected jar inventory")
        changed = []
        for name in b.namelist():
            before = a.read(name) if name in old else None
            after = b.read(name)
            if after != replacements.get(name, before):
                raise ValueError(f"unexpected content in {name}")
            if before != after:
                changed.append(name)
        if not changed:
            raise ValueError("missing probe")
        return sorted(changed)


def inspect(config, decks):
    entry, = (v for v in config["buildFiles"] if Path(v["path"]).name == "inspection.json")
    report = load_json(Path(entry["path"]))
    if report["version"] != "COMMANDER_INSPECTION_V3":
        raise ValueError("expected resolved printings")
    for seat, deck, player, check in zip(range(1, 5), decks, report["participants"],
                                          report["formatChecks"], strict=True):
        rules = check["rules"]
        if (player["seat"] != seat or check["seat"] != seat or player["profile"] != "Default"
                or any(player[flag] is not False for flag in ("attackOverride", "maxOverride", "mcEnabled"))
                or player["startingLife"] != 40 or digest(player["deck"]) != deck
                or digest(player["properties"]) != config["propertiesDigest"]
                or digest(check["resolvedPrintings"]) != config["deckFiles"][deck]["printingsDigest"]
                or rules["deckConformanceProblem"] or rules["cardsOutsideFormat"]
                or rules["mainCount"] + rules["commanders"] != 100):
            raise ValueError(f"unmatched inspection seat {seat}")
    return digest(report)


def settings(config):
    copy = config.copy()
    *command, home = copy["javaCommand"]
    if not home.startswith("-Duser.home="):
        raise ValueError("missing isolated home")
    copy["javaCommand"] = command
    del copy["classPath"]
    copy["buildFiles"] = [f for f in copy["buildFiles"] if Path(f["path"]).name != "inspection.json"]
    return copy, Path(home.split("=", 1)[1]).resolve()


def review(archive, pair, *, waits=False):
    source = load_json(HERE.parents[1] / "F4-E4-T5/advance-profile/live-results.json")[0]
    prior = load_json(archive / "plan.json")
    original = load_json(archive / "config.json")
    if digest(prior) != source["planDigest"] or digest(original) != prior["executionConfigDigest"]:
        raise ValueError("wrong archived configuration")
    expected, old_home = settings(original)
    homes = {old_home}
    result = {}
    paths = []
    for arm in ("reference", "capture"):
        config = load_json(pair / arm / "config.json")
        plan = load_json(pair / arm / "plan.json")
        checked_config(plan, config)
        verify_inputs(config["classPath"])
        current, home = settings(config)
        if (current != expected or home in homes or plan != dict(prior, executionConfigDigest=digest(config))
                or check_lineup(config, load_json(LINEUP)) != plan["decks"]
                or build_schedule(plan)["slots"] != build_schedule(prior)["slots"]):
            raise ValueError("unexpected inputs, home or schedule")
        homes.add(home)
        paths.append(config["classPath"])
        result[arm] = dict(planDigest=digest(plan), inspectionDigest=inspect(config, plan["decks"]),
                           classPathDigest=digest([j["sha256"] for j in config["classPath"]]))
    if result["reference"]["inspectionDigest"] != result["capture"]["inspectionDigest"]:
        raise ValueError("different inspection results")
    changed = {}
    for src, ref, marked in zip(original["classPath"], *paths, strict=True):
        name = Path(src["path"]).name
        if ref["sha256"] != src["sha256"]:
            raise ValueError("reference runtime changed")
        if name in MODULES:
            changed[name] = check_module(ref["path"], marked["path"], pair / "stock",
                                         pair / "marked", MODULES[name], waits=waits)
        elif ref["sha256"] != marked["sha256"]:
            raise ValueError("external dependency changed")
    if changed.keys() != MODULES.keys():
        raise ValueError("incomplete module set")
    return dict(result, jars=len(paths[0]), changed=changed, slots=len(build_schedule(prior)["slots"]))


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("archive", type=Path)
    parser.add_argument("pair", type=Path)
    parser.add_argument("--waits", action="store_true")
    print(json.dumps(review(**vars(parser.parse_args())), indent=2))
