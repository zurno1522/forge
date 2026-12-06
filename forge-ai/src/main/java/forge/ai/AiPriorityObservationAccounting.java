package forge.ai;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Fixed reactive-root counters. No engine objects or per-question history are retained. */
public final class AiPriorityObservationAccounting {
    public static final List<String> FIELDS = List.of("entered", "prepared", "omittedUnsupported", "omittedClosed",
            "omittedFailure", "callbackStarted", "callbackReturned", "callbackThrew", "finished",
            "publicationAttempts", "publicationReturned", "collectorReceived", "observationFailures");
    private final long[] counts = new long[FIELDS.size()];
    private long inFlight;
    private boolean closed;
    private boolean overflowed;
    private boolean scopeComplete = true;

    /** Only this ledger can create snapshots; aggregation never inspects live engine/controller state. */
    public static final class Snapshot {
        private final boolean closed;
        private final Map<String, Object> counts;

        private Snapshot(final boolean closed, final Map<String, Object> counts) {
            this.closed = closed;
            this.counts = AiDecisionEvent.freezeMap(counts);
        }

        public boolean closed() { return closed; }
        public Map<String, Object> counts() { return counts; }
    }

    enum Omission { UNSUPPORTED, CLOSED, FAILURE }

    synchronized Scope enter() {
        if (closed) { return null; }
        increment(0);
        if (inFlight == Long.MAX_VALUE) { scopeComplete = false; }
        inFlight = sum(inFlight, 1);
        return new Scope();
    }

    public synchronized void incomplete() { if (!closed) { scopeComplete = false; } }

    public synchronized void close() {
        if (closed) { return; }
        if (inFlight != 0 || counts[0] != counts[8]) { scopeComplete = false; }
        closed = true;
    }

    /** Called only after the collector has actually written a reactive parent, independently of source return. */
    public synchronized void collectorWrite() { if (!closed) { increment(11); } }

    /** Failed fixed ingress classification cannot honestly be assigned to an eligible question. */
    synchronized void unclassifiedFailure() {
        if (!closed) { increment(12); scopeComplete = false; }
    }

    public synchronized Snapshot snapshot() {
        final Map<String, Object> values = new LinkedHashMap<>();
        for (int i = 0; i < counts.length; i++) { values.put(FIELDS.get(i), counts[i]); }
        values.put("overflowed", overflowed);
        values.put("scopeComplete", scopeComplete && inFlight == 0 && counts[0] == counts[8]);
        return new Snapshot(closed, values);
    }

    /** Sum closed source/receipt ledgers; open/missing scopes remain explicitly incomplete. */
    public synchronized void merge(final Snapshot snapshot) {
        if (closed) { throw new IllegalStateException("Priority accounting aggregate is closed"); }
        scopeComplete &= snapshot.closed && Boolean.TRUE.equals(snapshot.counts.get("scopeComplete"));
        overflowed |= Boolean.TRUE.equals(snapshot.counts.get("overflowed"));
        for (int i = 0; i < counts.length; i++) {
            counts[i] = sum(counts[i], ((Number) snapshot.counts.get(FIELDS.get(i))).longValue());
        }
    }

    private long sum(final long left, final long right) {
        if (Long.MAX_VALUE - left < right) { overflowed = true; return Long.MAX_VALUE; }
        return left + right;
    }

    private void increment(final int index) { counts[index] = sum(counts[index], 1); }

    /** One original callback lifetime. Repeated notifications cannot double-count a transition. */
    final class Scope {
        private Omission omission = Omission.FAILURE;
        private boolean prepared;
        private boolean started;
        private boolean callbackFinished;
        private boolean publicationAttempted;
        private boolean publicationFinished;
        private boolean exited;

        private boolean open() { return !closed && !exited; }

        void omission(final Omission reason) {
            synchronized (AiPriorityObservationAccounting.this) {
                if (open() && !prepared) { omission = java.util.Objects.requireNonNull(reason); }
            }
        }

        void prepared() {
            synchronized (AiPriorityObservationAccounting.this) {
                if (open() && !prepared) { prepared = true; increment(1); }
            }
        }

        void callbackStarted() {
            synchronized (AiPriorityObservationAccounting.this) {
                if (open() && !started) { started = true; increment(5); }
            }
        }

        void callbackReturned() { callbackFinished(6); }
        void callbackThrew() { callbackFinished(7); }

        private void callbackFinished(final int index) {
            synchronized (AiPriorityObservationAccounting.this) {
                if (open() && started && !callbackFinished) { callbackFinished = true; increment(index); }
            }
        }

        void publicationAttempt() {
            synchronized (AiPriorityObservationAccounting.this) {
                if (open() && prepared && !publicationAttempted) { publicationAttempted = true; increment(9); }
            }
        }

        void publicationReturned() {
            synchronized (AiPriorityObservationAccounting.this) {
                if (open() && publicationAttempted && !publicationFinished) { publicationFinished = true; increment(10); }
            }
        }

        void failure() {
            synchronized (AiPriorityObservationAccounting.this) { if (open()) { increment(12); } }
        }

        void exit() {
            synchronized (AiPriorityObservationAccounting.this) {
                if (!open()) { return; }
                exited = true;
                if (inFlight > 0) { inFlight--; } else { scopeComplete = false; }
                if (!prepared) {
                    increment(switch (omission) { case UNSUPPORTED -> 2; case CLOSED -> 3; case FAILURE -> 4; });
                }
                if (started && !callbackFinished) { scopeComplete = false; }
                increment(8);
            }
        }
    }
}
