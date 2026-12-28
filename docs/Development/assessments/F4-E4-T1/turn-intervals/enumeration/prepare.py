"""Extend only the disposable wait-enabled fixed fixture."""
from pathlib import Path
import subprocess
import sys

if len(sys.argv) != 2:
    raise SystemExit("usage: prepare.py DEST")
dest = Path(sys.argv[1])
base = Path(__file__).resolve().parents[1] / "waits"
subprocess.run([sys.executable, "-B", base / "prepare.py", dest], check=True)


def edit(name, changes):
    path = dest / name
    text = path.read_text()
    for anchor, replacement in changes:
        if text.count(anchor) != 1:
            raise ValueError(f"Review {path}: {anchor}")
        text = text.replace(anchor, replacement)
    path.write_text(text)


write = '        waits.write(path.resolveSibling("waits.txt"), digest(path));'
edit("TurnCapture.java", [
    ("    private final Game game;", """    private final EnumerationCapture enumeration = new EnumerationCapture();
    public static EnumerationCapture.Selection selection(Game game, Player player) {
        var c = ACTIVE.get();
        if (c == null || c.invalid || c.game != game) { return null; }
        return c.enumeration.select(c.origin, c.seats.getOrDefault(player.getId(), -1));
    }

    private final Game game;"""),
    ("c.waits.open(c.number, c.sequence, seat);",
     "c.waits.open(c.number, c.sequence, seat); c.enumeration.open(c.number, c.sequence, seat);"),
    ("c.waits.close();", "c.waits.close(); c.enumeration.close();"),
    (write, write + """
        enumeration.write(path.resolveSibling("enumeration.txt"), digest(path.resolveSibling("waits.txt")));"""),
])

entry = "    private SpellAbility getSpellAbilityToPlay(final AiPriorityObservation.Invocation source) {"
invocation = "saList = ComputerUtilAbility.getSpellAbilities(cards, player);"
own = invocation + " // get the SA list early to check for copy SAs"
ordinary = "        if (saList.isEmpty()) {\n            " + invocation
early = "                if (ComputerUtilAbility.getFirstCopySASpell(saList) == null) {"
edit("AiController.java", [
    (entry, entry + "\n        final var lists = forge.view.TurnCapture.selection(game, player);"),
    (own, '''if (lists != null) { lists.begin("OWN", cards.size()); }
                ''' + own + '''
                if (lists != null) { lists.finish(saList); }'''),
    (early, early + "\n                    if (lists != null) { lists.ownStackPass(); }"),
    (ordinary, '''        if (saList.isEmpty()) {
            if (lists != null) { lists.begin("MAIN", cards.size()); }
            ''' + invocation + '''
            if (lists != null) { lists.finish(saList); }'''),
])
