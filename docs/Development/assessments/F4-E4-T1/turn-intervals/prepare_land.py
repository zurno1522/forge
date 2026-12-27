"""Build a disposable observation of the real planner and fallback predicate results."""
from pathlib import Path
import sys

source = Path("forge-ai/src/main/java/forge/ai/AiController.java").read_text()
for before, after in [
        ("LandPlanner.choose(player, landList, this::landEntersTapped)",
         "LandPlanner.choose(player, landList, c -> LandQuestions.answer(c, true, landEntersTapped(c)))"),
        ("if (landEntersTapped(land)) {", "if (LandQuestions.answer(land, false, landEntersTapped(land))) {")]:
    if source.count(before) != 1:
        raise ValueError(f"Review changed source: {before}")
    source = source.replace(before, after)
with (Path(sys.argv[1]) / "AiController.java").open("x") as output:
    output.write(source)
