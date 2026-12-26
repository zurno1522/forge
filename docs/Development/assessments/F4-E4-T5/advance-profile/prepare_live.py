"""Prepare disposable V11 sources for clock, advance and evaluation wait events."""
from pathlib import Path
import sys

ai = Path("forge-ai/src/main/java/forge/ai")
desktop = Path("forge-gui-desktop/src/main/java/forge/view")
dest = Path(sys.argv[1])
dest.mkdir()


def edit(path, *pairs):
    text = path.read_text()
    for before, after in pairs:
        if text.count(before) != 1:
            raise ValueError(f"Review changed source at {path} {before}")
        text = text.replace(before, after)
    (dest / path.name).write_text(text)


clock = '''    @jdk.jfr.Name("forge.Clock")
    @jdk.jfr.StackTrace(false)
    static final class Clock extends jdk.jfr.Event {
        public int turn;
        public long elapsed;
        static long read(int number, long origin) {
            Clock event = new Clock();
            event.begin();
            long timestamp = System.nanoTime();
            event.end();
            event.turn = number;
            event.elapsed = timestamp - origin;
            event.commit();
            return timestamp;
        }
    }

'''
edit(desktop / "CommanderBenchmarkProgress.java",
     ("    private final String planDigest;", clock + "    private final String planDigest;"),
     ("final long now = System.nanoTime();", "final long now = Clock.read(turn.turnNumber(), startNanos);"))
edit(desktop / "CommanderBenchmarkChild.java",
     ("final long matchStart = System.nanoTime();",
      "final long matchStart = CommanderBenchmarkProgress.Clock.read(-1, 0);"),
     ("final long matchNanos = System.nanoTime() - matchStart;",
      "final long matchNanos = CommanderBenchmarkProgress.Clock.read(0, matchStart) - matchStart;"))

worker = '''    @jdk.jfr.Name("forge.EvaluationWait")
    @jdk.jfr.StackTrace(false)
    static final class EvaluationWait extends jdk.jfr.Event {
        public long worker;
        public boolean copied;
        public boolean returned;
    }

'''
anchor = "    private final ThreadLocal<AiDecisionRecorder> evaluationDecision"
get = "chosen = future.get(Math.max(0, deadlineNanos - System.nanoTime()), TimeUnit.NANOSECONDS);"
edit(ai / "AiController.java", (anchor, worker + anchor),
     (get, '''EvaluationWait wait = new EvaluationWait();
                wait.worker = t.getId();
                wait.copied = game.isSimulationCopy();
                wait.begin();
                try {
                    ''' + get + '''
                    wait.returned = true;
                } finally {
                    wait.end();
                    wait.commit();
                }'''))

boundary = '''    @jdk.jfr.Name("forge.AdvanceBoundary")
    @jdk.jfr.StackTrace(false)
    static final class Boundary extends jdk.jfr.Event {
        public boolean before;
        public long offset;
    }

'''
edit(ai / "simulation/SearchEvidence.java", ("private final long start;", "final long start;"))
edit(ai / "simulation/RolloutGuard.java", ("    enum Site {", boundary + "    enum Site {"),
     ("final long now = clock.applyAsLong(site);", '''final long now;
        if (work != null && work.boundaries != null && (site == Site.BEFORE_ADVANCE || site == Site.AFTER_ADVANCE)) {
            final Boundary marker = new Boundary();
            marker.begin();
            now = clock.applyAsLong(site);
            marker.end();
            marker.offset = now - work.boundaries.start;
            marker.before = site == Site.BEFORE_ADVANCE;
            marker.commit();
        } else {
            now = clock.applyAsLong(site);
        }'''))

# A fresh executor per invokeAll creates workers on the waiting caller.
invoke = "observedFutures = executor.invokeAll(tasks, Math.max(1L, deadline - System.nanoTime()), TimeUnit.NANOSECONDS);"
edit(ai / "AiAttackController.java",
     (invoke, '''AiController.EvaluationWait wait = new AiController.EvaluationWait();
                    wait.worker = -1;
                    wait.copied = ai.getGame().isSimulationCopy();
                    wait.begin();
                    try {
                        ''' + invoke + '''
                        wait.returned = true;
                    } finally {
                        wait.end();
                        wait.commit();
                    }'''))
