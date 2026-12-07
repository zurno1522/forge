package forge.ai;

import forge.game.Game;
import forge.game.spellability.SpellAbility;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** One original reactive parent. No callback/provider is retained by an action attempt. */
final class AiPriorityDecisionRecorder {
    enum Status { COMPLETED, AI_TIMEOUT, ERROR }

    private volatile Game game;
    private volatile AiActionTracker tracker;
    private final Object selectionScope;
    private final AiPriorityCapture capture;
    private final AiPriorityObservationAccounting.Scope accounting;
    private final String decisionId;
    private final long playerId;
    private final long nativeThread = Thread.currentThread().getId();
    private final long started = System.nanoTime();
    private final Map<String, Object> entry;
    private boolean preparing;
    private boolean claimed;
    private boolean retired;
    private AiPriorityStages stages;
    private boolean stagesRequested;
    private String stageUnavailable = "UNSUPPORTED";
    private boolean stageFailure;
    private AiPriorityCandidates candidates;
    private boolean candidatesRequested;
    private String candidateUnavailable = "UNSUPPORTED";
    private boolean candidateFailure;
    private AiPriorityWorkers workers;
    private boolean workersRequested;
    private String workerUnavailable = "UNSUPPORTED";
    private boolean workerFailure;
    private AiPriorityStages.Cause finalCause = AiPriorityStages.Cause.UNKNOWN;
    private final AiPriorityEvaluation.Scope evaluationScope = new AiPriorityEvaluation.Scope();
    private final AiPriorityEvaluation[] evaluations = new AiPriorityEvaluation[5];
    private int evaluationRequests;
    private boolean evaluationFailure;
    private boolean preliminaryComplete = true;

    AiPriorityDecisionRecorder(final Game game, final long playerId, final long sequence,
            final AiPriorityCapture capture, final AiActionTracker tracker,
            final AiPriorityObservationAccounting.Scope accounting) {
        this.game = game; this.playerId = playerId; this.decisionId = playerId + ":" + sequence;
        this.capture = capture; this.tracker = tracker; this.accounting = accounting;
        selectionScope = tracker == null ? null : tracker.selectionScope();
        entry = capture.entry();
    }

    void retire() {
        final AiPriorityWorkers current;
        synchronized (this) {
            retired = true; stages = null; candidates = null; current = workers; workers = null;
            java.util.Arrays.fill(evaluations, null);
        }
        if (current != null) { current.close(); }
        capture.retire(); game = null; tracker = null;
    }

    /** Native coordinator only. Partial source wiring must not advertise a complete stage projection. */
    AiPriorityStages beginStages(final boolean completeScope) {
        if (!capture.coordinatorThread() || !capture.open()) { return null; }
        synchronized (this) {
            if (retired || preparing || claimed || stageFailure) { return null; }
            if (stagesRequested) { return stages; }
            stagesRequested = true;
        }
        // Optional reservation/allocation runs outside the lifetime lock; cutoff can revoke its late binding.
        final var created = AiPriorityStages.begin(capture, completeScope);
        final String refused = created == null ? capture.unavailableReason() : "UNSUPPORTED";
        synchronized (this) {
            if (retired || preparing || claimed || stageFailure) { return null; }
            stages = created; stageUnavailable = refused; return created;
        }
    }

    /** Coordinator-only partial scope until the worker source points are wired and reviewed. */
    AiPriorityCandidates beginCandidates() {
        if (!capture.coordinatorThread() || !capture.selectionOpen()) { return null; }
        synchronized (this) {
            if (retired || preparing || claimed || candidateFailure) { return null; }
            if (candidatesRequested) { return candidates; }
            candidatesRequested = true;
        }
        // Optional reservation/allocation runs outside the lifetime lock; cutoff can revoke its late binding.
        final var created = AiPriorityCandidates.begin(capture, false);
        final String refused = created == null ? capture.unavailableReason() : "UNSUPPORTED";
        synchronized (this) {
            if (retired || preparing || claimed || candidateFailure) { return null; }
            candidates = created; candidateUnavailable = refused; return created;
        }
    }

    void candidateFailed(final RuntimeException failure) {
        final AiPriorityCandidates current;
        synchronized (this) {
            if (retired || preparing || claimed || candidateFailure) { return; }
            candidatesRequested = true; candidateFailure = true; current = candidates;
        }
        if (current != null) { current.failed(failure); }
        else if (capture.selectionOpen()) { capture.observationFailure(failure); }
    }

    AiPriorityWorkers beginWorkers() {
        if (!capture.coordinatorThread() || !capture.selectionOpen()) { return null; }
        synchronized (this) {
            if (retired || preparing || claimed || workerFailure) { return null; }
            if (workersRequested) { return workers; }
            workersRequested = true;
        }
        // Optional reservation/allocation runs outside the lifetime lock; cutoff can revoke its late binding.
        final var created = AiPriorityWorkers.begin(capture, true);
        final String refused = created == null ? capture.unavailableReason() : "UNSUPPORTED";
        final boolean discard;
        synchronized (this) {
            discard = retired || preparing || claimed || workerFailure;
            if (!discard) { workers = created; workerUnavailable = refused; }
        }
        if (discard && created != null) { created.close(); }
        return discard ? null : created;
    }

    void workerFailed(final RuntimeException failure) {
        final AiPriorityWorkers current;
        synchronized (this) {
            if (retired || preparing || claimed || workerFailure) { return; }
            workersRequested = true; workerFailure = true; current = workers;
        }
        if (current != null) { current.failed(failure); }
        else if (capture.selectionOpen()) { capture.observationFailure(failure); }
    }

    /** Inactive caller API: one paid attempt per role, outside the lifetime lock. */
    AiPriorityEvaluation beginEvaluation(final AiPriorityEvaluation.Role role) {
        if (role == null || !capture.coordinatorThread() || !capture.selectionOpen()) { return null; }
        final int index = role.ordinal(), bit = 1 << index;
        synchronized (this) {
            if (retired || preparing || claimed || evaluationFailure || (evaluationRequests & bit) != 0) { return null; }
            evaluationRequests |= bit;
        }
        final var created = AiPriorityEvaluation.begin(capture, evaluationScope, role);
        synchronized (this) {
            if (retired || preparing || claimed || evaluationFailure) { return null; }
            evaluations[index] = created; return created;
        }
    }

    void evaluationFailed(final RuntimeException failure) {
        synchronized (this) {
            if (retired || preparing || claimed || evaluationFailure) { return; }
            evaluationFailure = true;
        }
        if (capture.selectionOpen()) { capture.observationFailure(failure); }
    }

    private boolean evaluationLive() { return capture.coordinatorThread() && capture.selectionOpen(); }
    private boolean ownsEvaluation(final AiPriorityEvaluation value) {
        return value != null && !retired && !preparing && !claimed && !evaluationFailure
                && value.ownedBy(evaluationScope) && evaluations[value.role().ordinal()] == value;
    }

    boolean bindEvaluation(final AiPriorityEvaluation value, final AiPriorityWorkers.Bank bank) {
        if (!evaluationLive()) { return false; }
        synchronized (this) {
            if (!ownsEvaluation(value) || workers == null || !workers.owns(bank) || bank.finished() || bank.evaluation != null || !value.bindable()) { return false; }
            if (!value.bind(bank.procedureScope(), bank.ordinal())) { return false; }
            bank.evaluation = value; return true;
        }
    }

    boolean observeEvaluation(final AiPriorityEvaluation value, final AiPriorityWorkers.Bank bank, final Boolean extraOffered) {
        if (!evaluationLive()) { return false; }
        synchronized (this) {
            return ownsEvaluation(value) && workers != null && workers.owns(bank) && bank.evaluation == value && bank.drained() != null
                    && value.observe(bank.procedureScope(), bank.ordinal(), bank.getOutcome(), bank.drained().workerOutcome(), extraOffered);
        }
    }

    boolean evaluationInputEmpty(final AiPriorityEvaluation value, final boolean nonnull) {
        if (!evaluationLive()) { return false; }
        synchronized (this) { return ownsEvaluation(value) && value.inputEmpty(nonnull); }
    }

    boolean evaluationResultEmpty(final AiPriorityEvaluation value, final boolean empty) {
        if (!evaluationLive()) { return false; }
        synchronized (this) { return ownsEvaluation(value) && value.resultEmpty(empty); }
    }

    void preliminaryPass(final AiPriorityEvaluation.Role role, final AiPriorityEvaluation value) {
        if (!evaluationLive() || role != AiPriorityEvaluation.Role.BEFORE_LAND && role != AiPriorityEvaluation.Role.ETB) { return; }
        synchronized (this) {
            if (retired || preparing || claimed || evaluationFailure) { return; }
            preliminaryComplete &= ownsEvaluation(value) && value.role() == role && value.preliminaryNormal();
        }
    }

    void singleEvaluationPass(final AiPriorityEvaluation value) {
        if (!evaluationLive()) { return; }
        synchronized (this) {
            if (!ownsEvaluation(value)) { return; }
            final var cause = value.singleCause(preliminaryComplete);
            if (cause != null) { finalCause = cause; }
        }
    }

    void emptyPoolPass(final AiPriorityEvaluation value, final boolean counter, final boolean extra, final boolean laterError, final boolean discovery) {
        if (!evaluationLive()) { return; }
        synchronized (this) {
            if (!ownsEvaluation(value)) { return; }
            final var cause = value.poolCause(preliminaryComplete, counter, extra, laterError, discovery);
            if (cause != null) { finalCause = cause; }
        }
    }

    /** Known final native scalar only, including sampled questions; never an inferred pool/legality result. */
    void finalCause(final AiPriorityStages.Cause value) {
        if (value == null || !capture.coordinatorThread() || !capture.open()) { return; }
        synchronized (this) { if (!retired && !preparing && !claimed) { finalCause = value; } }
    }

    void stageFailed(final RuntimeException failure) {
        synchronized (this) {
            if (retired || preparing || claimed) { return; }
            stagesRequested = true; stageFailure = true;
            if (stages != null) { stages.failed(); }
        }
        capture.observationFailure(failure);
    }

    private boolean current(final AiActionTracker source) {
        if (Thread.currentThread().getId() != nativeThread || !capture.open()) { return false; }
        synchronized (this) { if (retired || claimed) { return false; } }
        return source == null || selectionScope != null && source.selectionScope() == selectionScope;
    }

    private boolean claim(final AiActionTracker source) {
        if (!current(source)) { return false; }
        synchronized (this) {
            if (retired || claimed) { return false; }
            claimed = true; return true;
        }
    }

    private void failed(final RuntimeException failure) {
        final Game current = game;
        if (current != null && capture.open()) {
            if (accounting != null) { accounting.failure(); }
            current.recordEventObservationFailure(failure);
        }
    }

    private record Publication(AiDecisionEvent linked, AiDecisionEvent unavailable, AiPreparedActions actions) { }

    private Publication prepare(final List<SpellAbility> chosen, final Status status, final AiActionTracker source) {
        if (!current(source)) {
            if (accounting != null) { accounting.omission(AiPriorityObservationAccounting.Omission.CLOSED); }
            return null;
        }
        synchronized (this) {
            if (preparing || retired || claimed) { return null; }
            preparing = true;
        }
        try {
            if (status != Status.COMPLETED && chosen != null) { throw new IllegalArgumentException("Unreturned native actions"); }
            final long elapsed = Math.max(0, System.nanoTime() - started);
            final AiPriorityStages currentStages = stages;
            final Map<String, Object> stageProjection = currentStages != null ? currentStages.snapshot()
                    : stagesRequested ? AiPriorityCapture.unavailable(stageFailure ? "CAPTURE_FAILED" : stageUnavailable) : null;
            final AiPriorityCandidates currentCandidates = candidates;
            final Map<String, Object> candidateProjection = currentCandidates != null ? currentCandidates.snapshot()
                    : candidatesRequested ? AiPriorityCapture.unavailable(candidateFailure ? "CAPTURE_FAILED" : candidateUnavailable) : null;
            final AiPriorityWorkers currentWorkers = workers;
            final Map<String, Object> workerProjection = currentWorkers != null ? currentWorkers.snapshot()
                    : workersRequested ? AiPriorityCapture.unavailable(workerFailure ? "CAPTURE_FAILED" : workerUnavailable) : null;
            final var result = status == Status.ERROR ? null : capture.returned(chosen, decisionId, playerId);
            final var diagnostics = capture.unsupportedDiagnostics();
            final Map<String, Object> value = new LinkedHashMap<>();
            value.put("decisionSchemaVersion", 2); value.put("decisionType", "REACTIVE_PRIORITY_SELECTION");
            value.put("decisionId", decisionId); value.put("playerId", playerId); value.put("origin", "ENGINE_PRIORITY");
            value.put("actionExecutionSchemaVersion", 1); value.put("targetChoiceProvenanceSchemaVersion", 1);
            value.put("status", status.name()); value.put("elapsedNanos", elapsed); value.put("admission", capture.admission());
            value.put("entry", entry);
            value.put("nativeReturn", status == Status.ERROR ? "NOT_RETURNED" : chosen == null ? "NULL_LIST" : "NONNULL_LIST");
            value.put("passCause", status == Status.ERROR || chosen != null ? null : status == Status.AI_TIMEOUT ? "AI_TIMEOUT" : finalCause.name());
            value.put("returnedActions", result == null ? null : result.projection());
            value.put("selectedActions", List.of()); value.put("actionLinkCoverage", "UNAVAILABLE");
            value.put("candidateCoverage", "OBSERVED_REACTIVE_POLICY_WORK_V1");
            value.put("candidates", candidateProjection == null ? diagnostics : candidateProjection); value.put("stages", stageProjection == null ? diagnostics : stageProjection); value.put("workerProcedures", workerProjection == null ? diagnostics : workerProjection);
            final var unavailable = new AiDecisionEvent(value);
            final AiPreparedActions actions = result == null ? null : result.actions();
            if (actions != null || status != Status.ERROR && chosen == null) {
                value.put("selectedActions", actions == null ? List.of() : actions.selectedActions());
                value.put("actionLinkCoverage", "COMPLETE");
            }
            final var linked = new AiDecisionEvent(value);
            if (!current(source)) {
                if (accounting != null) { accounting.omission(AiPriorityObservationAccounting.Omission.CLOSED); }
                return null;
            }
            if (accounting != null) { accounting.prepared(); }
            return new Publication(linked, unavailable, actions);
        } finally { capture.closeCapture(); }
    }

    /** All-or-none registration before synchronous delivery, with detached refusal prepared in advance. */
    void publish(final List<SpellAbility> chosen, final Status status) {
        if (Thread.currentThread().getId() != nativeThread) { return; }
        synchronized (this) { if (retired || preparing || claimed) { return; } }
        final AiActionTracker source = tracker;
        AiActionTracker.Registration registration = null;
        try {
            final Publication publication = prepare(chosen, status, source);
            if (publication == null) { return; }
            AiActionTracker.PreparedSelection prepared = null;
            try {
                if (source != null && publication.actions != null) {
                    prepared = source.prepareSelected(selectionScope, publication.actions);
                }
            } catch (RuntimeException failure) { failed(failure); }
            if (!claim(source)) { return; }
            AiDecisionEvent event = publication.linked;
            if (publication.actions != null) {
                try { if (source != null) { registration = source.commitSelected(prepared); } }
                catch (RuntimeException failure) { failed(failure); }
                if (registration == null) {
                    if (source != null && source.selectionScope() != selectionScope) { return; }
                    event = publication.unavailable;
                }
            }
            if (registration == null && source != null && source.selectionScope() != selectionScope) { return; }
            final Game current = game;
            if (current == null || !capture.open()) {
                if (source != null) { source.rollbackSelected(registration); }
                return;
            }
            if (accounting != null) { accounting.publicationAttempt(); }
            current.fireEvent(event);
            if (accounting != null) { accounting.publicationReturned(); }
        } catch (RuntimeException failure) {
            if (source != null) { source.rollbackSelected(registration); }
            failed(failure);
        } catch (Error failure) {
            if (source != null) { source.rollbackSelected(registration); }
            if (accounting != null) { accounting.failure(); }
            throw failure;
        } finally { retire(); }
    }
}
