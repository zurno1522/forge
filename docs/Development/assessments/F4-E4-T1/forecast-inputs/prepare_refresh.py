"""Optional ST72d.4 experiment. Run after prepare.py on a fresh disposable build."""
from pathlib import Path
import sys

source = Path("forge-ai/src/main/java/forge/ai")
dest = Path(sys.argv[1])


def insert(name, anchor, addition):
    text = (source / name).read_text()
    if text.count(anchor) != 1:
        raise ValueError(f"Review changed {name}")
    with (dest / name).open("x") as output:
        output.write(text.replace(anchor, addition + anchor))


insert("AiCache.java", "    public static void clear() {", '''    static void discardBoardRatings(forge.game.player.Player attacker) {
        synchronized (dataMap) {
            dataMap.get("evaluateBoardPosition").removeIf(entry -> entry.get(1) == attacker);
        }
    }

''')
insert("AiController.java", "        final AiAttackController aiAtk = new AiAttackController(attacker);",
       "        if (game.isSimulationCopy()) { AiCache.discardBoardRatings(attacker); }\n")
