package forge.ai;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.List;
import java.util.concurrent.Future;

/** Primitive-only bounded sink. A worker slot cannot reach the engine-thread builder/frame. */
final class AiCombatWorkers {
    static final int MAX_SLOTS = 64;
    static final byte NOT_STARTED = 0, RUNNING = 1, RETURNED = 2, EXPIRED = 3, THREW = 4;
    private final byte[] states = new byte[MAX_SLOTS];
    private int enrolled;
    private boolean closed;

    static final class Slot {
        private final AiCombatWorkers sink;
        private final int index;
        private Slot(final AiCombatWorkers sink, final int index) { this.sink = sink; this.index = index; }
        void start() {
            synchronized (sink) {
                if (!sink.closed && sink.states[index] == NOT_STARTED) { sink.states[index] = RUNNING; }
            }
        }
        void terminal(final byte outcome) {
            synchronized (sink) {
                if (!sink.closed && sink.states[index] == RUNNING) { sink.states[index] = outcome; }
            }
        }
    }

    synchronized Slot enroll() {
        if (closed || enrolled == MAX_SLOTS) { return null; }
        return new Slot(this, enrolled++);
    }
    synchronized int enrolled() { return enrolled; }
    synchronized void close() { closed = true; }

    /** No Future call or engine code runs under the primitive lock. No input reference is retained. */
    Map<String, Object> freeze(final int totalTasks, final List<? extends Future<?>> futures,
            final boolean interrupted, final String enrollmentReason) {
        final int count;
        final int[] partition = new int[5];
        synchronized (this) {
            if (closed) { return null; }
            closed = true;
            count = enrolled;
            for (int i = 0; i < count; i++) { partition[states[i]]++; }
        }
        if (count == 0 || futures == null && !interrupted) { return null; }
        Integer cancelled = null;
        if (!interrupted) {
            int n = 0;
            for (int i = 0; i < count; i++) { if (futures.get(i).isCancelled()) { n++; } }
            cancelled = n;
        }
        final boolean complete = !interrupted && count == totalTasks && partition[NOT_STARTED] == 0
                && partition[RUNNING] == 0 && cancelled != null;
        final String reason = complete ? null : interrupted ? "INTERRUPTED"
                : count < totalTasks ? enrollmentReason == null ? "PREFIX_LIMIT" : enrollmentReason : "WORKERS_IN_FLIGHT";
        final Map<String, Object> stateCounts = new LinkedHashMap<>();
        stateCounts.put("NOT_STARTED", partition[NOT_STARTED]); stateCounts.put("RUNNING", partition[RUNNING]);
        stateCounts.put("RETURNED", partition[RETURNED]); stateCounts.put("EXPIRED", partition[EXPIRED]); stateCounts.put("THREW", partition[THREW]);
        final Map<String, Object> body = new LinkedHashMap<>();
        body.put("coverage", complete ? "COMPLETE" : "PREFIX"); body.put("totalTasks", totalTasks); body.put("enrolled", count);
        body.put("states", stateCounts); body.put("futureCancelled", cancelled); body.put("waitInterrupted", interrupted); body.put("reason", reason);
        return AiDecisionEvent.freezeMap(body);
    }

    /** Lives only on the engine stack. Never captured by a submitted Callable or a worker slot. */
    static final class Builder {
        private AiCombatRecorder frame;
        private AiCombatWorkers sink;
        private String reason;
        private boolean finished;
        Builder(final AiCombatRecorder frame) { this.frame = frame; }
        Slot enroll() {
            if (finished || frame == null || reason != null) { return null; }
            if (sink != null && sink.enrolled() == MAX_SLOTS) { reason = "PREFIX_LIMIT"; return null; }
            if (!frame.reserveWorker(sink)) { reason = frame.workerStopReason(); return null; }
            if (sink == null) {
                sink = new AiCombatWorkers();
                if (!frame.registerWorkers(sink)) { reason = "UNSUPPORTED"; return null; }
            }
            return sink.enroll();
        }
        void freeze(final int totalTasks, final List<? extends Future<?>> futures, final boolean interrupted) {
            if (finished) { return; }
            finished = true;
            final AiCombatRecorder current = frame;
            try {
                if (current == null) { return; }
                if (sink == null || !current.canFreezeWorkers()) {
                    if (sink != null) { sink.close(); }
                    current.omitWorkers();
                    return;
                }
                final var body = sink.freeze(totalTasks, futures, interrupted, reason);
                if (body == null) { current.omitWorkers(); }
                else { current.publishWorkers(body); }
            } catch (RuntimeException failure) {
                if (sink != null) { sink.close(); }
                if (current != null) { current.workersFailed(failure); }
            } finally {
                if (current != null) { current.releaseWorkers(sink); }
                frame = null;
                sink = null;
            }
        }
    }
}
