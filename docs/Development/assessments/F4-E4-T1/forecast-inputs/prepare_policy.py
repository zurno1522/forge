"""Compare copied defender policies after prepare.py. Optional deterministic race hooks."""
import argparse
from pathlib import Path
import subprocess
import sys

parser = argparse.ArgumentParser()
parser.add_argument("dest", type=Path)
parser.add_argument("policy", choices=("baseline", "refresh", "bypass"))
parser.add_argument("--publication", action="store_true")
parser.add_argument("--trigger", action="store_true")
args = parser.parse_args()
dest = args.dest
source = Path("forge-ai/src/main/java/forge/ai")
if not (dest / "AiAttackController.java").is_file() or (dest / "AiController.java").exists():
    parser.error("expected a fresh prepare.py build")


def edit(name, *changes):
    path = dest / name
    text = path.read_text()
    for before, after in changes:
        if text.count(before) != 1:
            raise ValueError(f"Review changed source in {name}: {before}")
        text = text.replace(before, after)
    path.write_text(text)


controller = "AiController.java"
if args.policy == "refresh":
    subprocess.run([sys.executable, "-B", Path(__file__).with_name("prepare_refresh.py"), dest], check=True)
else:
    (dest / controller).write_text((source / controller).read_text())

if args.policy == "bypass":
    edit(controller, ("new AiAttackController(attacker);",
                      "new AiAttackController(attacker, false, game.isSimulationCopy());"))
    constructor = "public AiAttackController(final Player ai, boolean nextTurn) {"
    select = "public static Player choosePreferredDefenderPlayer(Player ai, boolean forCombatDmg) {"
    edit("AiAttackController.java",
         (constructor + """
        this.ai = ai;
        defendingOpponent = choosePreferredDefenderPlayer(ai, true);""", constructor + """
        this(ai, nextTurn, false);
    }

    AiAttackController(Player ai, boolean nextTurn, boolean fresh) {
        this.ai = ai;
        defendingOpponent = choosePreferredDefenderPlayer(ai, true, fresh);"""),
         (select, select + """
        return choosePreferredDefenderPlayer(ai, forCombatDmg, false);
    }

    private static Player choosePreferredDefenderPlayer(Player ai, boolean forCombatDmg, boolean fresh) {"""),
         ("int score = ComputerUtil.evaluateBoardPosition(ai, opp);",
          """int score = fresh ? ComputerUtil.evaluateBoardPositionChanged(ai, opp)
                              : ComputerUtil.evaluateBoardPosition(ai, opp);"""))
    edit("ComputerUtil.java", ("private static int evaluateBoardPositionChanged(",
                               "static int evaluateBoardPositionChanged("))

if args.publication:
    start = "final AiAttackController aiAtk = new AiAttackController(attacker"
    edit(controller, (start, "PublicationProbe.beforeLookup(attacker);\n        " + start))
    edit("ComputerUtil.java", ("() -> evaluateBoardPositionChanged(ai, opponent),",
                              "() -> PublicationProbe.hold(evaluateBoardPositionChanged(ai, opponent)),"))

if args.trigger:
    threshold = "int lowLifeThreshold = Math.min(20, opp.getStartingLife());"
    edit("AiAttackController.java", (threshold, "TriggerRatings.record(opp, score);\n            " + threshold))
