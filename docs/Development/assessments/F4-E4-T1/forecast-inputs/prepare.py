"""Build isolated hooks at the actual forecast and post-exclusion boundaries."""
from pathlib import Path
import sys

source = Path("forge-ai/src/main/java/forge/ai")
dest = Path(sys.argv[1])
dest.mkdir()


def edit(name, *changes):
    text = (source / name).read_text()
    for before, after in changes:
        if text.count(before) != 1:
            raise ValueError(f"Review changed source in {name}: {before}")
        text = text.replace(before, after)
    (dest / name).write_text(text)


danger = "int predictNextCombatsDanger(Player ai, final List<Player> opps) {"
life = ("int predictNextCombatsRemainingLife(Player ai, boolean serious, boolean checkDiff, int payment, "
        "final CardCollection excludedBlockers, final List<Player> opps) {")
single = "Combat predictNextCombat(Player ai, Player opp, final CardCollection excludedBlockers) {"
edit("ComputerUtil.java",
     ('return AiCache.getCached("evaluateBoardPosition",',
      'ForecastStudy.rating(opponent, false);\n        return AiCache.getCached("evaluateBoardPosition",'),
     ("private static int evaluateBoardPositionChanged(final Player ai, final Player opponent) {",
      """private static int evaluateBoardPositionChanged(final Player ai, final Player opponent) {
        ForecastStudy.rating(opponent, true);"""),
     (danger, danger + '''
        return ForecastStudy.request(ForecastStudy.Kind.DANGER, ai, false, false, 0, null, opps,
                () -> runDanger(ai, opps));
    }

    private static int runDanger(Player ai, List<Player> opps) {'''),
     (life, life + '''
        return ForecastStudy.remaining(ForecastStudy.Kind.LIFE, ai, serious, checkDiff, payment, excludedBlockers, opps);
    }

    static ''' + life.replace("predictNextCombatsRemainingLife", "runLife")),
     ("predictNextCombatsRemainingLife(ai, true, true, 0 , null, List.of(opponent))",
      "ForecastStudy.remaining(ForecastStudy.Kind.BOARD, ai, true, true, 0, null, List.of(opponent))"),
     (single, single + '''
        return ForecastStudy.visit(opp, () -> timedCombat(ai, opp, excludedBlockers));
    }

    private static ''' + single.replace("predictNextCombat", "timedCombat")),
     ("block.assignBlockersForCombat(combat, excludedBlockers);",
      "block.assignBlockersForCombat(combat, excludedBlockers, ForecastStudy::blockers);"))

signature = "public void assignBlockersForCombat(final Combat combat, final CardCollection excludedBlockers) {"
edit("AiBlockController.java",
     (signature, signature + '''
        assignBlockersForCombat(combat, excludedBlockers, null);
    }

    void assignBlockersForCombat(Combat combat, CardCollection excludedBlockers,
                                 java.util.function.Consumer<List<Card>> observe) {'''),
     ("possibleBlockers.removeAll(excludedBlockers);\n        }",
      "possibleBlockers.removeAll(excludedBlockers);\n        }\n        if (observe != null) { observe.accept(possibleBlockers); }"))

def reserve(variable, kind):
    args = "ai, playAggro, pilotsNonAggroDeck, 0, notNeededAsBlockers"
    return (f"{variable} = ComputerUtil.predictNextCombatsRemainingLife({args});",
            f"{variable} = ForecastStudy.remaining(ForecastStudy.Kind.{kind}, {args}, ai.getOpponents());")


edit("AiAttackController.java", reserve("lastAcceptableBaselineLife", "BASELINE"),
     reserve("currentBaselineLife", "TRIAL"))
edit("BenchmarkCombatTiming.java", ("    void begin() {",
     "    static boolean active() { return ACTIVE.get() != null; }\n\n    void begin() {"))
