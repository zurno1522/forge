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
