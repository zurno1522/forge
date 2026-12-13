package forge.ai;

import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.locks.LockSupport;

/** Process-lifetime ownership boundary for a dedicated, externally supervised game JVM. */
public final class BenchmarkEvaluationBoundary {
    public static final int ABANDONED_EXIT = 86;
    private static volatile boolean supervised;

    private BenchmarkEvaluationBoundary() {}

    /** Called only at the dedicated child's entry point, before creating any controllers. */
    public static void enableForDedicatedProcess() {
        supervised = true;
    }

    static AtomicBoolean completionWitness() {
        return supervised ? new AtomicBoolean() : null;
    }

    static void abandon() {
        try {
            Runtime.getRuntime().halt(ABANDONED_EXIT);
        } finally {
            // If termination is denied, no game caller may unwind into a fallback.
            // The external supervisor's wall limit owns this process.
            for (;;) {
                Thread.interrupted();
                LockSupport.park();
            }
        }
    }
}
