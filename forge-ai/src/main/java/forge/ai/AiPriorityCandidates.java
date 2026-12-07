package forge.ai;

import forge.game.spellability.SpellAbility;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Bounded coordinator observations, not a legal-action list or a retained native candidate pool. */
final class AiPriorityCandidates {
    static final int MAX_ROWS = 64;
    // Identity getters, fixed scalars, own containers and row emission; charged before optional reads.
    private static final int ROW_WORK = 14;
    // Check-state container, initialization, reached scalar updates and final scalar copies.
    private static final int CHECK_WORK = 16;
    enum Point { PRE_FILTER, HEURISTIC, COUNTER_EXTRA, SEARCH_OFFERED, FINAL_RECHECK }
    enum Check { PASS, FAIL, NOT_REACHED, UNKNOWN }

    /** Explicit native check facts only; safe to pass without a recorder, capture or native object. */
    static final class Checks implements AiPriorityCheckState {
        Check canPlay = Check.NOT_REACHED;
        Check canTarget = Check.NOT_REACHED;
        Check canPay = Check.NOT_REACHED;
        @Override public void canPlay(final Check value) { if (value != null) { canPlay = value; } }
        @Override public void canTarget(final Check value) { if (value != null) { canTarget = value; } }
        @Override public void canPay(final Check value) { if (value != null) { canPay = value; } }
    }

    private final AiPriorityCapture capture;
    private final boolean completeScope;
    private final Object scope = new Object();
    private int reservedRows;
    private int pendingRows;
    private WorkerReservation pendingWorker;
    private List<Map<String, Object>> rows;
    private String stopped;
    private Map<String, Object> frozen;

    private AiPriorityCandidates(final AiPriorityCapture capture, final boolean completeScope) {
        this.capture = capture; this.completeScope = completeScope;
    }

    static AiPriorityCandidates begin(final AiPriorityCapture capture, final boolean completeScope) {
        return capture.coordinatorThread() && capture.reserveWork(2) ? new AiPriorityCandidates(capture, completeScope) : null;
    }

    private boolean live() {
        if (!capture.coordinatorThread() || frozen != null) { return false; }
        if (!capture.selectionOpen() || Thread.currentThread().isInterrupted()) { stopped = capture.unavailableReason(); return false; }
        return true;
    }

    private boolean active() { return stopped == null && live(); }

    private boolean room() {
        if (!active()) { return false; }
        if (pendingWorker != null) { stopped = "UNBOUND_REFERENCE"; return false; }
        if (reservedRows == MAX_ROWS) { stopped = "PREFIX_LIMIT"; return false; }
        return true;
    }

    /** Coordinator metadata only. No native object, capture, provider or bank is retained. */
    static final class WorkerReservation {
        private final Object scope;
        private final int capacity;
        private boolean claimed;
        private WorkerReservation(final Object scope, final int capacity) { this.scope = scope; this.capacity = capacity; }
    }

    boolean belongsTo(final AiPriorityCapture owner) { return capture == owner; }
    Object workerScope() { return scope; }
    int workerCapacity() {
        if (pendingRows != 0 && live() && stopped == null) { stopped = "UNBOUND_REFERENCE"; }
        return room() ? MAX_ROWS - reservedRows : -1;
    }

    void workerMissing(final String reason) { if (live() && stopped == null) { stopped = reason == null ? "UNBOUND_REFERENCE" : reason; } }

    /** The successfully charged bank owns both the scalar and bounded merge work. */
    boolean reserveWorker(final AiPriorityWorkers.Bank bank) {
        if (bank == null || bank.candidateScope() != scope || bank.reservation != null || bank.drained() != null || pendingRows != 0 || !room()
                || bank.capacity() > MAX_ROWS - reservedRows) { return false; }
        final var token = new WorkerReservation(scope, bank.capacity());
        reservedRows += token.capacity; pendingWorker = token; bank.reservation = token; return true;
    }

    /** Own immutable bounded records only: no work admission, native identity read or input-list traversal. */
    boolean mergeWorker(final AiPriorityWorkers.Bank bank) {
        if (bank == null || bank.reservation == null || bank.reservation.scope != scope || bank.reservation.claimed
                || bank.reservation != pendingWorker || bank.drained() == null || !live()
                || "CAPTURE_FAILED".equals(stopped) || "UNBOUND_REFERENCE".equals(stopped)) { return false; }
        final var token = bank.reservation; final var drain = bank.drained();
        token.claimed = true; pendingWorker = null;
        if (drain.rows().size() > token.capacity || drain.rows().size() > AiPriorityWorkers.MAX_SCALARS) {
            stopped = "UNBOUND_REFERENCE"; return false;
        }
        try {
            for (final var row : drain.rows()) {
                if (!live()) { return false; }
                if (!append(row.abilityId(), row.sourceId(), Point.HEURISTIC, row.opinion(), row.canPlay(), row.canTarget(), row.canPay())) { return false; }
            }
            if ("CAPTURE_FAILED".equals(drain.scalarReason()) || stopped == null) { stopped = drain.scalarReason(); }
            return true;
        } catch (RuntimeException failure) { failed(failure); return false; }
    }

    private boolean reserve(final int work) {
        if (!capture.reserveWork(work)) { stopped = capture.unavailableReason(); return false; }
        return true;
    }

    /** Detached single-use coordinator slot: no ability, capture, parent or getter callback is retained. */
    static final class Assessment {
        private final Object scope;
        private final Long abilityId;
        private final Long sourceId;
        private final Point point;
        private final Checks checks;
        private boolean claimed;
        private Assessment(final Object scope, final Long abilityId, final Long sourceId, final Point point, final boolean checkState) {
            this.scope = scope; this.abilityId = abilityId; this.sourceId = sourceId; this.point = point;
            checks = checkState ? new Checks() : null;
        }
        Checks checks() { return checks; }
    }

    Assessment beginAssessment(final SpellAbility ability, final Point point) {
        return beginAssessment(ability, point, false);
    }

    Assessment beginHeuristic(final SpellAbility ability) { return beginAssessment(ability, Point.HEURISTIC, true); }

    private Assessment beginAssessment(final SpellAbility ability, final Point point, final boolean checkState) {
        if (point == null || !room() || !reserve(ROW_WORK + (checkState ? CHECK_WORK : 0) + (rows == null ? 1 : 0))) { return null; }
        reservedRows++; pendingRows++;
        try {
            Long abilityId = null, sourceId = null;
            if (ability != null) {
                final long id = ability.getId(); if (!active()) { return null; }
                final var host = ability.getHostCard(); if (!active()) { return null; }
                if (host != null) {
                    final long hostId = host.getId(); if (!active()) { return null; }
                    abilityId = id; sourceId = hostId;
                }
            }
            return active() ? new Assessment(scope, abilityId, sourceId, point, checkState) : null;
        } catch (RuntimeException failure) { failed(failure); return null; }
    }

    boolean finish(final Assessment assessment, final AiPlayDecision opinion, final Check canPlay,
            final Check canTarget, final Check canPay) {
        if (assessment == null || assessment.scope != scope || assessment.claimed || canPlay == null
                || canTarget == null || canPay == null || !live()
                || "CAPTURE_FAILED".equals(stopped) || "UNBOUND_REFERENCE".equals(stopped)) { return false; }
        assessment.claimed = true; pendingRows--;
        try {
            return append(assessment.abilityId, assessment.sourceId, assessment.point, opinion, canPlay, canTarget, canPay);
        } catch (RuntimeException failure) { failed(failure); return false; }
    }

    private boolean append(final Long abilityId, final Long sourceId, final Point point, final AiPlayDecision opinion,
            final Check canPlay, final Check canTarget, final Check canPay) {
        if (rows == null) { rows = new ArrayList<>(); }
        final Map<String, Object> row = new LinkedHashMap<>();
        row.put("ordinal", rows.size() + 1); row.put("abilityId", abilityId); row.put("sourceId", sourceId);
        row.put("point", point.name()); row.put("opinion", opinion == null ? null : opinion.name());
        row.put("checks", Map.of("canPlay", canPlay.name(), "canTarget", canTarget.name(), "canPay", canPay.name()));
        final var detached = AiDecisionEvent.freezeMap(row);
        if (!live()) { return false; }
        rows.add(detached); return true;
    }

    boolean record(final SpellAbility ability, final Point point, final AiPlayDecision opinion,
            final Check canPlay, final Check canTarget, final Check canPay) {
        return finish(beginAssessment(ability, point), opinion, canPlay, canTarget, canPay);
    }

    /** Only actual picker arguments, with bounded charged iterator probes; no size/count/copy or validation scan. */
    void offered(final Iterable<SpellAbility> approved, final Iterable<SpellAbility> extras) {
        if (visit(approved, Point.SEARCH_OFFERED, Check.UNKNOWN)) { visit(extras, Point.SEARCH_OFFERED, Check.UNKNOWN); }
    }

    void exclusions(final Iterable<SpellAbility> values) { visit(values, Point.PRE_FILTER, Check.UNKNOWN); }

    private boolean visit(final Iterable<SpellAbility> values, final Point point, final Check check) {
        if (!room() || !reserve(1)) { return false; }
        try {
            if (values == null) { stopped = "UNBOUND_REFERENCE"; return false; }
            final var iterator = values.iterator();
            while (room() && reserve(1)) {
                final boolean more = iterator.hasNext(); if (!active()) { return false; }
                if (!more) { return true; }
                if (!reserve(1)) { return false; }
                final var ability = iterator.next(); if (!active()) { return false; }
                if (!record(ability, point, null, check, check, check)) { return false; }
            }
        } catch (RuntimeException failure) { failed(failure); }
        return false;
    }

    void failed(final RuntimeException failure) {
        if (capture.coordinatorThread() && frozen == null) {
            stopped = capture.selectionOpen() ? "CAPTURE_FAILED" : capture.unavailableReason();
            if (capture.selectionOpen()) { capture.observationFailure(failure); }
        }
    }

    Map<String, Object> snapshot() {
        if (frozen != null) { return frozen; }
        if (!capture.coordinatorThread()) { return AiPriorityCapture.unavailable("UNSUPPORTED"); }
        if (!capture.selectionOpen() || Thread.currentThread().isInterrupted()) { return AiPriorityCapture.unavailable(capture.unavailableReason()); }
        if (stopped == null && reservedRows == MAX_ROWS) { stopped = "PREFIX_LIMIT"; }
        if (stopped == null && (pendingRows != 0 || pendingWorker != null)) { stopped = "UNBOUND_REFERENCE"; }
        if (rows == null && !completeScope && stopped == null) {
            frozen = AiPriorityCapture.unavailable("UNSUPPORTED"); return frozen;
        }
        if (stopped == null) { reserve(1); }
        final Map<String, Object> value = new LinkedHashMap<>();
        value.put("coverage", stopped == null && completeScope ? "COMPLETE" : "PREFIX");
        value.put("value", rows == null ? List.of() : rows);
        value.put("reason", stopped != null ? stopped : completeScope ? null : "UNSUPPORTED");
        frozen = AiDecisionEvent.freezeMap(value); rows = null; return frozen;
    }
}
