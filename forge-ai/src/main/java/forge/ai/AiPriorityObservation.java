package forge.ai;

import forge.game.Game;
import forge.game.event.Event;
import forge.game.event.EventEmissionObserver;
import forge.game.phase.PhaseHandler;
import forge.game.phase.PhaseType;
import forge.game.phase.PriorityDecisionRequest;
import forge.game.spellability.SpellAbility;

import java.util.List;

/** Explicit original-controller setup and one active native frame; no ambient request or callback registry. */
final class AiPriorityObservation {
    private final PlayerControllerAi owner;
    private final AiController brain;
    private final Game game;
    private final AiPriorityObservationAccounting accounting = new AiPriorityObservationAccounting();
    private Invocation active;
    private boolean closed;

    AiPriorityObservation(final PlayerControllerAi owner) {
        this.owner = owner; brain = owner.getAi(); game = owner.getPlayer().getGame();
        game.observeEventEmission(new EventEmissionObserver() {
            @Override public void capture(final Event event) { }
            @Override public void close() { retireCapture(); accounting.close(); }
        });
    }

    AiPriorityObservationAccounting accounting() { return accounting; }

    Invocation begin(final PriorityDecisionRequest request, final PhaseHandler nativePhase, final boolean nativeClass) {
        Invocation invocation = null;
        try {
            if (request == null || request.origin() != PriorityDecisionRequest.Origin.ENGINE_PRIORITY
                    || !game.isRecordingAiDecisions() || game.isSimulationCopy()) { return null; }
            synchronized (this) { if (closed) { return null; } }
            // Use the actual native window, never a malformed request or a failed V1 recorder as a new family.
            if (nativePhase.getPlayerTurn() == owner.getPlayer()
                    && (nativePhase.is(PhaseType.MAIN1) || nativePhase.is(PhaseType.MAIN2)) && game.getStack().isEmpty()) { return null; }
            final var scope = accounting.enter();
            if (scope == null) { return null; }
            invocation = new Invocation(scope); scope.callbackStarted();
            if (!nativeClass || owner.getAi() != brain) { invocation.omit(AiPriorityObservationAccounting.Omission.UNSUPPORTED); return invocation; }
            synchronized (this) {
                if (closed) { invocation.omit(AiPriorityObservationAccounting.Omission.CLOSED); return invocation; }
                if (active != null) { invocation.omit(AiPriorityObservationAccounting.Omission.UNSUPPORTED); return invocation; }
                active = invocation;
            }
            final var capture = AiPriorityCapture.begin(owner, request, scope);
            if (capture == null) {
                invocation.omit(!game.isRecordingAiDecisions() || Thread.currentThread().isInterrupted()
                        ? AiPriorityObservationAccounting.Omission.CLOSED : AiPriorityObservationAccounting.Omission.UNSUPPORTED);
                return invocation;
            }
            if (!invocation.bind(capture)) { return invocation; }
            if (invocation.retired() || !capture.open()) { invocation.omit(AiPriorityObservationAccounting.Omission.CLOSED); return invocation; }
            final AiActionTracker tracker = brain.recordedActionTracker();
            if (invocation.retired() || !capture.open()) { invocation.omit(AiPriorityObservationAccounting.Omission.CLOSED); return invocation; }
            final var recorder = new AiPriorityDecisionRecorder(game, owner.getPlayer().getId(), game.nextAiDecisionSequence(), capture, tracker, scope);
            invocation.bind(recorder);
            return invocation;
        } catch (RuntimeException failure) {
            final boolean open = game.isRecordingAiDecisions() && owner.ownsInputContext() && owner.getAi() == brain
                    && (invocation == null || !invocation.retired());
            if (!open) {
                if (invocation == null) { accounting.incomplete(); }
                else { invocation.omit(AiPriorityObservationAccounting.Omission.CLOSED); invocation.retire(false); }
            } else {
                if (invocation == null) { accounting.unclassifiedFailure(); }
                else { invocation.failed(); }
                game.recordEventObservationFailure(failure);
            }
            return invocation;
        } catch (Error failure) {
            if (invocation == null) { accounting.unclassifiedFailure(); }
            else { invocation.scope.failure(); end(invocation); }
            accounting.incomplete();
            throw failure;
        }
    }

    /** Authoritative cutoff never waits for a native getter/callback or takes a tracker lock. */
    void retireCapture() {
        final Invocation current;
        synchronized (this) { closed = true; current = active; active = null; }
        if (current != null) { current.retire(true); }
    }

    void end(final Invocation invocation) {
        if (invocation == null) { return; }
        synchronized (this) { if (active == invocation) { active = null; } }
        invocation.retire(false); invocation.scope.exit();
    }

    static final class Invocation {
        private final AiPriorityObservationAccounting.Scope scope;
        private AiPriorityCapture capture;
        private AiPriorityDecisionRecorder recorder;
        private boolean retired;
        private boolean nativeFinished;
        private boolean omissionAssigned;
        private boolean planning;

        private Invocation(final AiPriorityObservationAccounting.Scope scope) { this.scope = scope; }

        private boolean bind(final AiPriorityCapture value) {
            synchronized (this) { if (!retired) { capture = value; planning = true; return true; } }
            value.retire(); return false;
        }

        private void bind(final AiPriorityDecisionRecorder value) {
            synchronized (this) { if (!retired) { recorder = value; return; } }
            value.retire();
        }

        private synchronized boolean retired() { return retired; }

        synchronized boolean suppressesPlanning() { return !retired && planning; }

        private synchronized AiPriorityDecisionRecorder nativeOwner() { return retired || nativeFinished ? null : recorder; }

        void beginStages() {
            final var current = nativeOwner();
            if (current != null) {
                try { current.beginStages(true); }
                catch (RuntimeException failure) { current.stageFailed(failure); }
            }
        }

        void beginWorkers() {
            final var current = nativeOwner();
            if (current != null) {
                try { current.beginWorkers(); }
                catch (RuntimeException failure) { current.workerFailed(failure); }
            }
        }

        AiPriorityEvaluation beginEvaluation(final AiPriorityEvaluation.Role role) {
            final var current = nativeOwner();
            if (current == null) { return null; }
            try { return current.beginEvaluation(role); }
            catch (RuntimeException failure) { current.evaluationFailed(failure); return null; }
        }

        void evaluationInputEmpty(final AiPriorityEvaluation value, final boolean nonnull) {
            if (value == null) { return; }
            final var current = nativeOwner();
            if (current != null) {
                try { current.evaluationInputEmpty(value, nonnull); }
                catch (RuntimeException failure) { current.evaluationFailed(failure); }
            }
        }

        void evaluationResultEmpty(final AiPriorityEvaluation value, final boolean empty) {
            if (value == null) { return; }
            final var current = nativeOwner();
            if (current != null) {
                try { current.evaluationResultEmpty(value, empty); }
                catch (RuntimeException failure) { current.evaluationFailed(failure); }
            }
        }

        void preliminaryPass(final AiPriorityEvaluation.Role role, final AiPriorityEvaluation value) {
            final var current = nativeOwner();
            if (current != null) {
                try { current.preliminaryPass(role, value); }
                catch (RuntimeException failure) { current.evaluationFailed(failure); }
            }
        }

        void singleEvaluationPass(final AiPriorityEvaluation value) {
            if (value == null) { return; }
            final var current = nativeOwner();
            if (current != null) {
                try { current.singleEvaluationPass(value); }
                catch (RuntimeException failure) { current.evaluationFailed(failure); }
            }
        }

        void emptyPoolPass(final AiPriorityEvaluation value, final boolean counter, final boolean extra, final boolean error, final boolean discovery) {
            if (value == null) { return; }
            final var current = nativeOwner();
            if (current != null) {
                try { current.emptyPoolPass(value, counter, extra, error, discovery); }
                catch (RuntimeException failure) { current.evaluationFailed(failure); }
            }
        }

        AiPriorityWorkers.Bank beginWorker(final AiPriorityEvaluation evaluation) {
            final var bank = beginWorker();
            if (evaluation != null && bank != null) {
                final var current = nativeOwner();
                if (current != null) {
                    try { current.bindEvaluation(evaluation, bank); }
                    catch (RuntimeException failure) { current.evaluationFailed(failure); }
                }
            }
            return bank;
        }

        AiPriorityWorkers.Bank beginWorker() {
            final var current = nativeOwner();
            if (current == null) { return null; }
            try {
                final var facts = current.beginWorkers();
                if (facts == null) { return null; }
                AiPriorityCandidates candidates = null;
                try { candidates = current.beginCandidates(); }
                catch (RuntimeException failure) { current.candidateFailed(failure); }
                return candidates == null ? facts.bank(false) : facts.bank(candidates);
            } catch (RuntimeException failure) { current.workerFailed(failure); return null; }
        }

        void workerFinished(final AiPriorityWorkers.Bank bank, final AiPriorityWorkers.GetOutcome get, final boolean cancel,
                final Boolean joinInterrupted, final Boolean alive, final Boolean stop, final Boolean unsupported) {
            workerFinished(bank, get, cancel, joinInterrupted, alive, stop, unsupported, null);
        }

        void workerFinished(final AiPriorityWorkers.Bank bank, final AiPriorityWorkers.GetOutcome get, final boolean cancel,
                final Boolean joinInterrupted, final Boolean alive, final Boolean stop, final Boolean unsupported, final AiPriorityEvaluation evaluation) {
            final var current = nativeOwner();
            if (current == null || bank == null) { return; }
            try {
                final var facts = current.beginWorkers();
                if (facts == null || facts.finish(bank, get, cancel, joinInterrupted, alive, stop, unsupported) == null) { return; }
            } catch (RuntimeException failure) { current.workerFailed(failure); }
            if (bank.reservation != null) {
                try {
                    final var candidates = current.beginCandidates();
                    if (candidates != null) { candidates.mergeWorker(bank); }
                } catch (RuntimeException failure) { current.candidateFailed(failure); }
            }
            if (evaluation != null && bank.drained() != null) {
                try { current.observeEvaluation(evaluation, bank, bank.drained().extraOffered()); }
                catch (RuntimeException failure) { current.evaluationFailed(failure); }
            }
        }

        void excluded(final SpellAbility ability) {
            candidate(ability, AiPriorityCandidates.Point.PRE_FILTER, null, AiPriorityCandidates.Check.UNKNOWN,
                    AiPriorityCandidates.Check.UNKNOWN, AiPriorityCandidates.Check.UNKNOWN);
        }

        AiPriorityCandidates.Assessment beginCounter(final SpellAbility ability) { return beginAssessment(ability, AiPriorityCandidates.Point.COUNTER_EXTRA); }
        AiPriorityCandidates.Assessment beginRecheck(final SpellAbility ability) { return beginAssessment(ability, AiPriorityCandidates.Point.FINAL_RECHECK); }

        AiPriorityCandidates.Assessment beginHeuristic(final SpellAbility ability) {
            final var current = nativeOwner();
            if (current == null) { return null; }
            try {
                final var facts = current.beginCandidates();
                return facts == null ? null : facts.beginHeuristic(ability);
            } catch (RuntimeException failure) { current.candidateFailed(failure); return null; }
        }

        void heuristicFinished(final AiPriorityCandidates.Assessment assessment, final AiPlayDecision opinion) {
            if (assessment == null) { return; }
            final var checks = assessment.checks();
            finishAssessment(assessment, opinion, checks.canPlay, checks.canTarget, checks.canPay);
        }

        private AiPriorityCandidates.Assessment beginAssessment(final SpellAbility ability, final AiPriorityCandidates.Point point) {
            final var current = nativeOwner();
            if (current == null) { return null; }
            try {
                final var facts = current.beginCandidates();
                return facts == null ? null : facts.beginAssessment(ability, point);
            } catch (RuntimeException failure) { current.candidateFailed(failure); return null; }
        }

        void rechecked(final AiPriorityCandidates.Assessment assessment, final AiPlayDecision opinion) {
            finishAssessment(assessment, opinion, AiPriorityCandidates.Check.UNKNOWN, AiPriorityCandidates.Check.UNKNOWN, AiPriorityCandidates.Check.UNKNOWN);
        }

        void counterChecks(final AiPriorityCandidates.Assessment assessment, final AiPriorityCandidates.Check canPlay,
                final AiPriorityCandidates.Check canTarget, final AiPriorityCandidates.Check canPay) {
            finishAssessment(assessment, null, canPlay, canTarget, canPay);
        }

        private void finishAssessment(final AiPriorityCandidates.Assessment assessment, final AiPlayDecision opinion,
                final AiPriorityCandidates.Check canPlay, final AiPriorityCandidates.Check canTarget, final AiPriorityCandidates.Check canPay) {
            final var current = nativeOwner();
            if (current == null || assessment == null) { return; }
            try {
                final var facts = current.beginCandidates();
                if (facts != null) { facts.finish(assessment, opinion, canPlay, canTarget, canPay); }
            } catch (RuntimeException failure) { current.candidateFailed(failure); }
        }

        private void candidate(final SpellAbility ability, final AiPriorityCandidates.Point point, final AiPlayDecision opinion,
                final AiPriorityCandidates.Check canPlay, final AiPriorityCandidates.Check canTarget, final AiPriorityCandidates.Check canPay) {
            final var current = nativeOwner();
            if (current == null) { return; }
            try {
                final var facts = current.beginCandidates();
                if (facts != null) { facts.record(ability, point, opinion, canPlay, canTarget, canPay); }
            } catch (RuntimeException failure) { current.candidateFailed(failure); }
        }

        void offered(final Iterable<SpellAbility> approved, final Iterable<SpellAbility> extras) { candidateList(approved, extras, false); }
        void exclusions(final Iterable<SpellAbility> values) { candidateList(values, null, true); }

        private void candidateList(final Iterable<SpellAbility> first, final Iterable<SpellAbility> second, final boolean exclusions) {
            final var current = nativeOwner();
            if (current == null) { return; }
            try {
                final var facts = current.beginCandidates();
                if (facts != null) {
                    if (exclusions) { facts.exclusions(first); } else { facts.offered(first, second); }
                }
            } catch (RuntimeException failure) { current.candidateFailed(failure); }
        }

        void branch(final AiPriorityStages.Branch value) { stage(AiPriorityStages.Point.POLICY_BRANCH, value, false, null); }
        void mustRespond(final boolean value) { stage(AiPriorityStages.Point.MUST_RESPOND, null, value, null); }
        void searchMode(final AiPriorityStages.SearchMode value) { stage(AiPriorityStages.Point.SEARCH_MODE, value, false, null); }
        void searchResult(final forge.ai.simulation.FlatMonteCarloPicker.Result value) { stage(AiPriorityStages.Point.SEARCH_RESULT, null, false, value); }
        void targetApplication(final boolean value) { stage(AiPriorityStages.Point.TARGET_APPLICATION, null, value, null); }
        void finalRecheck(final boolean value) { stage(AiPriorityStages.Point.FINAL_RECHECK, null, value, null); }
        void fallback(final AiPriorityStages.Fallback value) { stage(AiPriorityStages.Point.FALLBACK, value, false, null); }
        void ownStackVeto() { stage(AiPriorityStages.Point.OWN_STACK_VETO, null, true, null); }

        void cause(final AiPriorityStages.Cause value) {
            final var current = nativeOwner();
            if (current != null) {
                try { current.finalCause(value); }
                catch (RuntimeException failure) { current.stageFailed(failure); }
            }
        }

        /** Typed immediate dispatch only: no provider/callback allocation or root capture on a worker. */
        private void stage(final AiPriorityStages.Point point, final Enum<?> tag, final boolean scalar,
                final forge.ai.simulation.FlatMonteCarloPicker.Result result) {
            final var current = nativeOwner();
            if (current == null) { return; }
            try {
                final var facts = current.beginStages(true);
                if (facts == null) { return; }
                switch (point) {
                    case POLICY_BRANCH -> facts.branch((AiPriorityStages.Branch) tag);
                    case MUST_RESPOND -> facts.mustRespond(scalar);
                    case SEARCH_MODE -> facts.searchMode((AiPriorityStages.SearchMode) tag);
                    case SEARCH_RESULT -> facts.searchResult(result);
                    case TARGET_APPLICATION -> facts.targetApplication(scalar);
                    case FINAL_RECHECK -> facts.finalRecheck(scalar);
                    case FALLBACK -> facts.fallback((AiPriorityStages.Fallback) tag);
                    case OWN_STACK_VETO -> facts.ownStackVeto();
                }
            } catch (RuntimeException failure) { current.stageFailed(failure); }
        }

        private synchronized void omit(final AiPriorityObservationAccounting.Omission reason) {
            if (!omissionAssigned) { omissionAssigned = true; scope.omission(reason); }
        }

        private void failed() {
            synchronized (this) { if (retired) { return; } }
            scope.failure(); omit(AiPriorityObservationAccounting.Omission.FAILURE);
            final AiPriorityCapture current;
            synchronized (this) { current = capture; capture = null; }
            if (current != null) { current.retire(); }
        }

        void returned(final List<SpellAbility> chosen, final AiPriorityDecisionRecorder.Status status) {
            final AiPriorityDecisionRecorder current;
            synchronized (this) {
                if (nativeFinished) { return; }
                nativeFinished = true; current = retired ? null : recorder;
            }
            scope.callbackReturned();
            if (current != null) { current.publish(chosen, status); }
        }

        /** Preserve the original native throwable; secondary observation errors cannot replace it. */
        void threw(final Throwable failure) {
            final AiPriorityDecisionRecorder current;
            synchronized (this) {
                if (nativeFinished) { return; }
                nativeFinished = true; current = retired ? null : recorder;
            }
            scope.callbackThrew();
            if (current != null) {
                try { current.publish(null, AiPriorityDecisionRecorder.Status.ERROR); }
                catch (RuntimeException | Error secondary) { if (secondary != failure) { failure.addSuppressed(secondary); } }
            }
        }

        private void retire(final boolean cutoff) {
            final AiPriorityCapture previousCapture;
            final AiPriorityDecisionRecorder previousRecorder;
            synchronized (this) {
                if (retired) { return; }
                retired = true; previousCapture = capture; capture = null; previousRecorder = recorder; recorder = null;
            }
            if (cutoff) { omit(AiPriorityObservationAccounting.Omission.CLOSED); }
            if (previousRecorder != null) { previousRecorder.retire(); }
            if (previousCapture != null) { previousCapture.retire(); }
        }
    }
}
