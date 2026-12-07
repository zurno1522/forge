package forge.ai;

import forge.game.spellability.SpellAbility;
import forge.game.ObservationPermission;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

/** Coordinator-owned bounded reservations. Only Sink may cross into a native evaluation task. */
final class AiPriorityWorkers {
    static final int MAX_BANKS = 8, MAX_SCALARS = 16, SLOT_WORK = 12, CONTROL_WORK = 32;
    enum GetOutcome { RETURNED, TIMED_OUT, INTERRUPTED, ERROR }
    enum WorkerOutcome { UNKNOWN, RETURNED, EXPIRED, THREW }
    record Scalar(Long abilityId, Long sourceId, AiPlayDecision opinion, AiPriorityCandidates.Check canPlay,
                  AiPriorityCandidates.Check canTarget, AiPriorityCandidates.Check canPay) { }
    record Drain(List<Scalar> rows, boolean scalarComplete, String scalarReason, WorkerOutcome workerOutcome,
                 boolean observationFailed, boolean extraOffered) { }

    /** No native object, owner, capture, parent, State, Throwable, observer, callback or supplier field. */
    static final class Sink {
        private final int capacity;
        private final boolean scalarScope;
        private final String limitReason;
        private final ObservationPermission recordingPermission, controlPermission;
        private final long[] abilities, sources;
        private final int[] facts;
        private final AtomicInteger state = new AtomicInteger(); // open, closing, immutable cutoff
        private final AtomicLong workerThread = new AtomicLong();
        private volatile int next, committed, outcome;
        private volatile boolean failed, truncated, unbound, scalarClosed, interrupted, extraOffered;
        private int frozenCount, frozenNext, frozenOutcome;
        private boolean frozenFailed, frozenTruncated, frozenUnbound, frozenRevoked, frozenScalarClosed, frozenInterrupted, frozenExtraOffered;
        private Drain drained;

        private Sink(final int capacity, final boolean scalarScope, final String limitReason,
                final ObservationPermission recordingPermission, final ObservationPermission controlPermission) {
            this.capacity = capacity; this.scalarScope = scalarScope; this.limitReason = limitReason;
            this.recordingPermission = recordingPermission; this.controlPermission = controlPermission;
            abilities = new long[capacity]; sources = new long[capacity]; facts = new int[capacity];
        }

        boolean enterWorker() {
            if (state.get() != 0 || !permitted()) { return false; }
            final long thread = Thread.currentThread().getId();
            return workerThread.compareAndSet(0, thread) || workerThread.get() == thread;
        }

        private boolean permitted() { return recordingPermission.isOpen() && controlPermission.isOpen(); }
        private boolean workerOpen() { return state.get() == 0 && permitted() && workerThread.get() == Thread.currentThread().getId(); }
        private boolean readable() {
            if (!workerOpen() || failed || unbound || scalarClosed || interrupted) { return false; }
            if (Thread.currentThread().isInterrupted()) { interrupted = true; return false; }
            return true;
        }

        /** Failed-get observation cutoff only; native computation/terminal flags keep their original lifecycle. */
        void stopScalarReads() { scalarClosed = true; }

        Assessment beginAssessment(final SpellAbility ability) {
            return beginAssessment(ability, false);
        }

        Assessment beginHeuristic(final SpellAbility ability) { return beginAssessment(ability, true); }

        private Assessment beginAssessment(final SpellAbility ability, final boolean heuristic) {
            if (!scalarScope || !readable()) { return null; }
            if (next == capacity) { truncated = true; return null; }
            final int index = next++;
            try {
                long abilityId = 0, sourceId = 0; boolean bound = false;
                if (ability != null) {
                    abilityId = ability.getId(); if (!readable()) { return null; }
                    final var host = ability.getHostCard(); if (!readable()) { return null; }
                    if (host != null) { sourceId = host.getId(); if (!readable()) { return null; } bound = true; }
                }
                return readable() ? new Assessment(this, index, abilityId, sourceId, bound, heuristic) : null;
            } catch (RuntimeException failure) {
                // Failure is a fixed flag: retaining the Throwable could retain an arbitrary engine graph.
                if (readable()) { failed = true; }
                return null;
            }
        }

        void returned() { terminal(1); }
        void expired() { terminal(2); }
        void threw() { terminal(3); }
        void offeredExtra() { if (!extraOffered && workerOpen()) { extraOffered = true; } }
        private void terminal(final int value) { if (workerOpen()) { outcome = value; } }

        /** Fixed primitive cutoff only; never waits for an in-flight getter or native computation. */
        void close() {
            if (!state.compareAndSet(0, 1)) { return; }
            frozenCount = committed; frozenNext = next; frozenOutcome = outcome;
            frozenFailed = failed; frozenTruncated = truncated; frozenUnbound = unbound;
            frozenRevoked = !permitted(); frozenScalarClosed = scalarClosed; frozenInterrupted = interrupted;
            frozenExtraOffered = extraOffered;
            state.set(2);
        }

        private boolean commit(final Assessment value, final AiPlayDecision opinion) {
            if (!readable() || value.claimed) { return false; }
            if (value.index != committed) { unbound = true; return false; }
            value.claimed = true;
            abilities[value.index] = value.abilityId; sources[value.index] = value.sourceId;
            facts[value.index] = (value.bound ? 1 : 0) | (value.canPlay.ordinal() << 1)
                    | (value.canTarget.ordinal() << 3) | (value.canPay.ordinal() << 5)
                    | ((opinion == null ? 0 : opinion.ordinal() + 1) << 7);
            // Single writer, immutable prior rows. A racing cutoff can discard this private slot.
            if (!readable()) { return false; }
            committed = value.index + 1; return true;
        }

        private Drain drain() {
            close();
            // A concurrent root cutoff has already revoked publication; do not wait on its closer.
            if (state.get() != 2) { return new Drain(List.of(), false, "CLOSED", WorkerOutcome.UNKNOWN, false, false); }
            if (drained != null) { return drained; }
            final var rows = new ArrayList<Scalar>();
            final var checks = AiPriorityCandidates.Check.values(); final var opinions = AiPlayDecision.values();
            for (int i = 0; i < frozenCount; i++) {
                final int bits = facts[i], opinion = bits >>> 7; final boolean bound = (bits & 1) != 0;
                rows.add(new Scalar(bound ? abilities[i] : null, bound ? sources[i] : null,
                        opinion == 0 ? null : opinions[opinion - 1], checks[(bits >>> 1) & 3],
                        checks[(bits >>> 3) & 3], checks[(bits >>> 5) & 3]));
            }
            final String reason = !scalarScope ? "UNSUPPORTED" : frozenRevoked ? "CLOSED" : frozenFailed ? "CAPTURE_FAILED"
                    : frozenInterrupted ? "INTERRUPTED" : frozenScalarClosed ? "CLOSED" : frozenTruncated ? limitReason : frozenUnbound || frozenNext != frozenCount || frozenOutcome == 0 ? "UNBOUND_REFERENCE" : null;
            drained = new Drain(List.copyOf(rows), reason == null, reason, WorkerOutcome.values()[frozenOutcome], frozenFailed, frozenExtraOffered);
            return drained;
        }
    }

    /** Detached worker-local handle; never contains a native ability, parent or root-owned scope tag. */
    static final class Assessment implements AiPriorityCheckState {
        private final Sink sink;
        private final int index;
        private final long abilityId, sourceId;
        private final boolean bound;
        private boolean claimed;
        private AiPriorityCandidates.Check canPlay = AiPriorityCandidates.Check.UNKNOWN;
        private AiPriorityCandidates.Check canTarget = AiPriorityCandidates.Check.UNKNOWN;
        private AiPriorityCandidates.Check canPay = AiPriorityCandidates.Check.UNKNOWN;
        private Assessment(final Sink sink, final int index, final long abilityId, final long sourceId, final boolean bound, final boolean heuristic) {
            this.sink = sink; this.index = index; this.abilityId = abilityId; this.sourceId = sourceId; this.bound = bound;
            if (heuristic) { canPlay = canTarget = canPay = AiPriorityCandidates.Check.NOT_REACHED; }
        }
        @Override public void canPlay(final AiPriorityCandidates.Check value) { if (value != null && !claimed && sink.readable()) { canPlay = value; } }
        @Override public void canTarget(final AiPriorityCandidates.Check value) { if (value != null && !claimed && sink.readable()) { canTarget = value; } }
        @Override public void canPay(final AiPriorityCandidates.Check value) { if (value != null && !claimed && sink.readable()) { canPay = value; } }
        boolean finish(final AiPlayDecision opinion) { return sink.commit(this, opinion); }
    }

    /** Coordinator token. The task extracts only sink; it must not capture this token or the pool. */
    static final class Bank {
        private final Object scope;
        private final int ordinal;
        final Sink sink;
        private final Object candidateScope;
        AiPriorityCandidates.WorkerReservation reservation;
        private boolean finished;
        private Drain drained;
        AiPriorityEvaluation evaluation;
        private GetOutcome get;
        private Map<String, Object> receipt;
        private Bank(final Object scope, final int ordinal, final Sink sink, final Object candidateScope) { this.scope = scope; this.ordinal = ordinal; this.sink = sink; this.candidateScope = candidateScope; }
        Object candidateScope() { return candidateScope; }
        int capacity() { return sink.capacity; }
        Drain drained() { return drained; }
        Object procedureScope() { return scope; }
        int ordinal() { return ordinal; }
        boolean finished() { return finished; }
        GetOutcome getOutcome() { return get; }
    }

    private final AiPriorityCapture capture;
    private final boolean completeScope;
    private final Object scope = new Object();
    private final Bank[] banks = new Bank[MAX_BANKS];
    private int count, reservedScalars;
    private volatile boolean closed;
    private String stopped;
    private Map<String, Object> frozen;

    private AiPriorityWorkers(final AiPriorityCapture capture, final boolean completeScope) { this.capture = capture; this.completeScope = completeScope; }
    static AiPriorityWorkers begin(final AiPriorityCapture capture, final boolean completeScope) {
        return capture.coordinatorThread() && capture.reserveWork(3) ? new AiPriorityWorkers(capture, completeScope) : null;
    }
    int reservedScalars() { return reservedScalars; }
    boolean owns(final Bank bank) { return bank != null && bank.scope == scope; }

    Bank bank(final boolean scalarScope) {
        return bank(scalarScope, MAX_SCALARS, null);
    }

    /** Only a successfully charged bank may reserve this question's candidate capacity. */
    Bank bank(final AiPriorityCandidates candidates) {
        if (!capture.coordinatorThread() || candidates == null || !candidates.belongsTo(capture)) { return null; }
        final int maximum = candidates.workerCapacity();
        if (maximum < 0) { return bank(false); }
        final var created = bank(true, maximum, candidates.workerScope());
        if (created == null) { candidates.workerMissing(closed || frozen != null ? "CLOSED" : stopped != null ? stopped : capture.unavailableReason()); }
        else if (!candidates.reserveWorker(created)) { created.sink.stopScalarReads(); candidates.workerMissing("UNBOUND_REFERENCE"); }
        return created;
    }

    private Bank bank(final boolean scalarScope, final int maximum, final Object candidateScope) {
        if (!capture.coordinatorThread() || closed || frozen != null || stopped != null || !capture.selectionOpen() || Thread.currentThread().isInterrupted()) { return null; }
        if (count == MAX_BANKS) { stopped = "PREFIX_LIMIT"; return null; }
        final int desired = scalarScope ? Math.min(maximum, MAX_SCALARS - reservedScalars) : 0;
        String refusal = "PREFIX_LIMIT";
        for (int slots = desired; slots >= 0; slots--) {
            if (!capture.reserveWork(CONTROL_WORK + slots * SLOT_WORK)) { refusal = capture.unavailableReason(); continue; }
            final var sink = new Sink(slots, scalarScope, refusal, capture.recordingPermission(), capture.controlPermission());
            final var bank = new Bank(scope, count + 1, sink, candidateScope);
            synchronized (this) {
                if (closed || frozen != null) { sink.close(); return null; }
                banks[count++] = bank; reservedScalars += slots;
            }
            return bank;
        }
        stopped = refusal; return null;
    }

    Drain finish(final Bank bank, final GetOutcome get, final boolean cancelRequested, final Boolean joinInterrupted,
            final Boolean aliveAtCheck, final Boolean stopAttempted, final Boolean stopUnsupported) {
        if (!capture.coordinatorThread() || bank == null || bank.scope != scope) { return null; }
        synchronized (this) {
            if (closed || frozen != null || bank.finished) { return null; }
            bank.finished = true;
        }
        final var drained = bank.sink.drain();
        bank.drained = drained;
        if (drained.observationFailed() && !closed && capture.selectionOpen()) {
            capture.observationFailure(new IllegalStateException("Reactive worker observation failed"));
        }
        if (get == null) { if (stopped == null) { stopped = "UNBOUND_REFERENCE"; } return drained; }
        final Map<String, Object> value = new LinkedHashMap<>();
        value.put("ordinal", bank.ordinal); value.put("getOutcome", get.name()); value.put("workerOutcome", drained.workerOutcome().name());
        value.put("cancelRequested", cancelRequested); value.put("joinInterrupted", joinInterrupted); value.put("aliveAtCheck", aliveAtCheck);
        value.put("stopAttempted", stopAttempted); value.put("stopUnsupported", stopUnsupported);
        final var receipt = AiDecisionEvent.freezeMap(value);
        synchronized (this) { if (!closed && frozen == null) { bank.receipt = receipt; bank.get = get; } }
        return drained;
    }

    void failed(final RuntimeException failure) {
        if (!capture.coordinatorThread() || closed || frozen != null) { return; }
        stopped = "CAPTURE_FAILED";
        synchronized (this) { for (int i = 0; i < count; i++) { banks[i].sink.close(); } }
        if (!closed && capture.selectionOpen()) { capture.observationFailure(failure); }
    }

    /** Only bounded metadata/CAS cutoffs under this lock; no engine getter or worker wait. */
    synchronized void close() {
        closed = true;
        for (int i = 0; i < count; i++) { banks[i].sink.close(); }
    }

    Map<String, Object> snapshot() {
        if (frozen != null) { return frozen; }
        if (!capture.coordinatorThread()) { return AiPriorityCapture.unavailable("UNSUPPORTED"); }
        if (closed) { return AiPriorityCapture.unavailable("CLOSED"); }
        if (!capture.selectionOpen() || Thread.currentThread().isInterrupted()) { return AiPriorityCapture.unavailable(capture.unavailableReason()); }
        if (stopped == null && !capture.reserveWork(1)) { stopped = capture.unavailableReason(); }
        final var rows = new ArrayList<Map<String, Object>>();
        for (int i = 0; i < count; i++) {
            final var bank = banks[i]; bank.sink.close();
            if (bank.receipt == null) { if (stopped == null) { stopped = "UNBOUND_REFERENCE"; } break; }
            rows.add(bank.receipt);
        }
        if (count == MAX_BANKS && stopped == null) { stopped = "PREFIX_LIMIT"; }
        if (rows.isEmpty() && stopped == null && !completeScope) { frozen = AiPriorityCapture.unavailable("UNSUPPORTED"); close(); return frozen; }
        final Map<String, Object> value = new LinkedHashMap<>();
        value.put("coverage", stopped == null && completeScope ? "COMPLETE" : "PREFIX"); value.put("value", rows);
        value.put("reason", stopped != null ? stopped : completeScope ? null : "UNSUPPORTED");
        frozen = AiDecisionEvent.freezeMap(value); close(); return frozen;
    }
}
