"""Add evaluation timing to the disposable fixed or V11 child build."""
from pathlib import Path
import subprocess
import sys

here = Path(__file__).resolve().parent
base = here.parent / "capture"
if len(sys.argv) < 2:
    raise SystemExit("usage: prepare.py DEST [--child]")
dest = Path(sys.argv[1])
subprocess.run([sys.executable, "-B", base / "prepare.py", dest, *sys.argv[2:]], check=True)


def generate(src, edits):
    text = src.read_text()
    for old, new in edits:
        if text.count(old) != 1:
            raise ValueError(f"Review {src}: {old}")
        text = text.replace(old, new)
    (dest / src.name).write_text(text)


generate(base / "TurnCapture.java", [
    ("    private final Game game;", """    private final WaitCapture waits = new WaitCapture();
    public static WaitCapture.Evaluation evaluation(Game game, Player player) {
        var c = ACTIVE.get();
        if (c == null || c.invalid || c.game != game) { return null; }
        return c.waits.begin(c.origin, c.seats.getOrDefault(player.getId(), -1));
    }

    private final Game game;"""),
    ('        c.add(System.nanoTime() - c.origin, "enter", action, seat);',
     '''        if ("priority".equals(action)) { c.waits.open(c.number, c.sequence, seat); }
        c.add(System.nanoTime() - c.origin, "enter", action, seat);'''),
    ('        c.add(System.nanoTime() - c.origin, "exit", action, c.actors[--c.depth]);',
     '''        c.add(System.nanoTime() - c.origin, "exit", action, c.actors[--c.depth]);
        if ("priority".equals(action)) { c.waits.close(); }'''),
    ("    }\n\n    @Override public void close()", """        waits.write(path.resolveSibling("waits.txt"), digest(path));
    }

    @Override public void close()"""),
])

# Keep the shared deadline expression, wait, exception handlers and cleanup in place.
sort = "        if (ComputerUtilAbility.sortSpellAbilities(all)) { // put best spells first"
anchor = sort + "\n            reportSortFallback(all);\n        }\n\n        // read on this thread"
generate(dest / "AiController.java", [
    (anchor, "        final var probe = forge.view.TurnCapture.evaluation(game, player);\n" + anchor),
    ("int workerOutcome = 3;", """int workerOutcome = 3;
                if (probe != null) { probe.workerStart(); }"""),
    ("if (timing != null) { timing.finish(workerOutcome); }",
     """if (probe != null) { probe.workerEnd(workerOutcome); }
                    if (timing != null) { timing.finish(workerOutcome); }"""),
    ("t.setDaemon(true);\n            t.start();",
     """t.setDaemon(true);
            if (probe != null) { probe.launch(t.getId()); }
            t.start();"""),
    ("                chosen = future.get(Math.max(0, deadlineNanos",
     """                if (probe != null) { probe.waitStart(); }
                chosen = future.get(Math.max(0, deadlineNanos"""),
    ("                getOutcome = AiPriorityWorkers.GetOutcome.RETURNED;",
     """                if (probe != null) { probe.waitEnd("RETURNED"); }
                getOutcome = AiPriorityWorkers.GetOutcome.RETURNED;"""),
    ("                try {\n                    if (sink != null) { sink.stopScalarReads(); }",
     """                if (probe != null) { probe.waitEnd(getOutcome.name()); }
                try {
                    if (sink != null) { sink.stopScalarReads(); }"""),
    ("                    cancelRequested = true;",
     """                    if (probe != null) { probe.cancelStart(); }
                    cancelRequested = true;"""),
    ("                // TODO mark some as skipped to increase chance to find something playable next priority",
     """                if (probe != null) { probe.cancelEnd(aliveAtCheck, joinInterrupted); }
                // TODO mark some as skipped to increase chance to find something playable next priority"""),
])

if sys.argv[2:] == ["--child"]:
    binding = '        Files.writeString(output.resolveSibling("edges.sha256"), binding, StandardOpenOption.CREATE_NEW);'
    generate(dest / "TurnCapture.java", [
        (binding, binding + r"""
        Files.writeString(output.resolveSibling("waits.sha256"),
                digest(output.resolveSibling("edges.sha256")) + " " + digest(output.resolveSibling("waits.txt")) + "\n",
                StandardOpenOption.CREATE_NEW);"""),
    ])
