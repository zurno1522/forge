package forge.ai;

import java.util.function.LongSupplier;

/** Optional, scalar-only diagnostics for the dedicated benchmark JVM's spell evaluation workers. */
final class BenchmarkCombatTiming {
    static final boolean ENABLED = Boolean.getBoolean("forge.benchmark.combatTiming");
    private static final ThreadLocal<BenchmarkCombatTiming> ACTIVE = new ThreadLocal<>();

    private final LongSupplier clock;
    private long started, elapsed, predictionStart, predictionNanos, calls, empty, aborted;
    private int depth, outcome;

    BenchmarkCombatTiming(final LongSupplier clock) {
        this.clock = clock;
    }

    // Each evaluation runs on a fresh worker. Predictions outside that worker are out of scope.
    void begin() {
        ACTIVE.set(this);
        started = clock.getAsLong();
    }

    static BenchmarkCombatTiming enterPrediction() {
        final BenchmarkCombatTiming timing = ACTIVE.get();
        if (timing != null && timing.depth++ == 0) {
            timing.calls++;
            timing.predictionStart = timing.clock.getAsLong();
        }
        return timing;
    }

    void leavePrediction(final boolean returned, final boolean noAttackers) {
        if (--depth == 0) {
            predictionNanos += clock.getAsLong() - predictionStart;
            if (!returned) { aborted++; }
            else if (noAttackers) { empty++; }
        }
    }

    void finish(final int workerOutcome) {
        elapsed = clock.getAsLong() - started;
        outcome = workerOutcome;
        ACTIVE.remove();
    }

    // The coordinator reads only after observing completion. A cancelled task may never have run.
    String line(final boolean copy, final int turn, final AiPriorityWorkers.GetOutcome wait) {
        final String result = switch (outcome) {
            case 1 -> "RETURNED";
            case 2 -> "EXPIRED";
            case 3 -> "THREW";
            default -> "UNOBSERVED";
        };
        return "COMBAT_WORKER_V1 " + (copy ? "COPY" : "MAIN") + " " + turn + " " + wait + " "
                + result + " " + elapsed + " " + calls + " " + empty + " " + aborted + " " + predictionNanos;
    }
}
