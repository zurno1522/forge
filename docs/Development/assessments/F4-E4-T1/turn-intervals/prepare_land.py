"""Build disposable observation or one-choice reuse for the real land entry predicate."""
import argparse
from pathlib import Path

parser = argparse.ArgumentParser()
parser.add_argument("dest", type=Path)
parser.add_argument("--reuse", action="store_true")
args = parser.parse_args()

source = Path("forge-ai/src/main/java/forge/ai/AiController.java").read_text()
anchor = "if (landList.size() > 1 && getBoolProperty(AiProps.LAND_PLANNER)) {"
planner = "c -> LandQuestions.answer(c, true, landEntersTapped(c))"
fallback = "c -> LandQuestions.answer(c, false, landEntersTapped(c))"
if args.reuse:
    declaration = "final var tapped = new java.util.IdentityHashMap<Card, Boolean>();\n        "
    planner = "card -> tapped.computeIfAbsent(card, " + planner + ")"
    fallback = "tapped.computeIfAbsent(land, " + fallback + ")"
else:
    declaration = ""
    fallback = "LandQuestions.answer(land, false, landEntersTapped(land))"
for before, after in [
        (anchor, declaration + anchor),
        ("LandPlanner.choose(player, landList, this::landEntersTapped)",
         "LandPlanner.choose(player, landList, " + planner + ")"),
        ("if (landEntersTapped(land)) {", "if (" + fallback + ") {")]:
    if source.count(before) != 1:
        raise ValueError(f"Review changed source: {before}")
    source = source.replace(before, after)
with (args.dest / "AiController.java").open("x") as output:
    output.write(source)
