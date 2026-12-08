package forge.ai;

import forge.game.Game;
import forge.game.ObservationPermission;
import forge.game.card.CardCollectionView;
import forge.game.event.MulliganObservationContext;
import forge.game.mulligan.MulliganDecisionRequest;
import forge.game.player.Player;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;

/** Original-owner mulligan adapter, explicitly enabled by trace setup. */
final class AiMulliganObservation {
    enum Path { SMART, STANDARD, SMART_FALLBACK }

    /** One-use native method permit. No engine/provider/frame back-reference or public wire ID. */
    static final class NativeCall { private NativeCall() { } }
    private final Object lifetime = new Object();
    private volatile PlayerControllerAi owner;
    private volatile Game game;
    private final AiObservationAccounting ledger;
    private volatile boolean retired;
    private Lease preparing;
    private Frame pending;

    /** Contains no owner, request, native view, provider or Game. */
    static final class Lease {
        final ObservationPermission recording;
        final ObservationPermission control;
        Lease(ObservationPermission recording, ObservationPermission control) { this.recording = recording; this.control = control; }
        boolean open() { return recording.isOpen() && control.isOpen(); }
    }

    AiMulliganObservation(PlayerControllerAi owner, AiObservationAccounting ledger) {
        this.owner = Objects.requireNonNull(owner); this.game = owner.getPlayer().getGame();
        this.ledger = Objects.requireNonNull(ledger);
        if (!ledger.supportsSourceFreeDiagnostics()) { throw new IllegalArgumentException("Mulligan observation requires source-free accounting V2"); }
    }

    boolean keep(Player first, int count, MulliganDecisionRequest request, BooleanSupplier nativeCall) {
        final var original = owner;
        return observe(false, request, () -> AiMulliganCapture.supportsKeep(original, first, count, request),
                lease -> createKeep(lease, original, first, count, request), nativeCall::getAsBoolean);
    }

    CardCollectionView bottom(CardCollectionView hand, int count, MulliganDecisionRequest request, Supplier<CardCollectionView> nativeCall) {
        final var original = owner;
        return observe(true, request, () -> AiMulliganCapture.supportsBottom(original, hand, count, request),
                lease -> createBottom(lease, original, hand, count, request), nativeCall);
    }

    // Deliberately outside lifetime locks; module tests can pause these real factory boundaries.
    AiMulliganCapture createKeep(Lease lease, PlayerControllerAi original, Player first, int count, MulliganDecisionRequest request) {
        return leaseCurrent(lease) ? AiMulliganCapture.beginKeep(original, first, count, request) : null;
    }
    AiMulliganCapture createBottom(Lease lease, PlayerControllerAi original, CardCollectionView hand, int count, MulliganDecisionRequest request) {
        return leaseCurrent(lease) ? AiMulliganCapture.beginBottom(original, hand, count, request) : null;
    }

    private boolean leaseCurrent(Lease lease) {
        synchronized (lifetime) { return !retired && preparing == lease && lease.open(); }
    }
    private boolean current(Frame frame) { synchronized (lifetime) { return !retired && pending == frame; } }
    private boolean alive(Lease lease) { return !retired && lease != null && lease.open(); }

    /** No native getter, factory, snapshot or callback under this lifetime guard. */
    void retire() {
        final Frame previous;
        synchronized (lifetime) {
            retired = true; preparing = null; previous = pending; pending = null; owner = null; game = null;
        }
        if (previous != null) { previous.capture.retire(); }
    }

    boolean matchesPending(MulliganDecisionRequest request) {
        final Frame frame;
        synchronized (lifetime) { frame = pending; }
        return frame != null && current(frame) && frame.capture.callbackClosed() && frame.startReturned
                && frame.terminalReturned && frame.capture.matches(request);
    }

    private Frame pendingFrame() { synchronized (lifetime) { return pending; } }

    NativeCall claimNative(boolean bottom) {
        final var frame = pendingFrame();
        if (frame == null) { return null; }
        try { return frame.claimNative(bottom); }
        catch (RuntimeException failure) { frame.metadataFailed(failure); return null; }
        catch (Error failure) { frame.scope.failure(); throw failure; }
    }

    void nativePolicy(NativeCall call, Path path) {
        if (call == null) { return; }
        final var frame = pendingFrame();
        if (frame == null) { return; }
        try { frame.policy(call, path); }
        catch (RuntimeException failure) { frame.stageDisabled = true; frame.omittedEvidence++; frame.metadataFailed(failure); }
        catch (Error failure) { frame.scope.failure(); throw failure; }
    }

    void releaseNative(NativeCall call) {
        if (call == null) { return; }
        final var frame = pendingFrame();
        if (frame != null && frame.nativeCall == call && frame.nativeThread == Thread.currentThread().getId()) { frame.methodOpen = false; }
    }

    static MulliganDecisionRequest question(MulliganObservationContext context) {
        if (context instanceof MulliganObservationContext.KeepApplied c) { return c.request(); }
        if (context instanceof MulliganObservationContext.MulliganSelected c) { return c.request(); }
        if (context instanceof MulliganObservationContext.MoveReturned c) { return c.request(); }
        if (context instanceof MulliganObservationContext.BatchIterated c) { return c.request(); }
        if (context instanceof MulliganObservationContext.Close c) { return c.request(); }
        return null;
    }

    AiChoiceEvent engineEvidence(MulliganObservationContext context) {
        final var frame = pendingFrame(); final var request = question(context);
        if (frame == null || frame.nativeThread != Thread.currentThread().getId() || frame.publishing || frame.observingEngine || !frame.capture.callbackClosed()
                || !frame.capture.sameQuestion(request) || !frame.accepts(context)) { return null; }
        final boolean close = !(context instanceof MulliganObservationContext.MoveReturned);
        frame.observingEngine = true;
        try {
            if (!frame.startReturned || !frame.terminalReturned || !current(frame) || !alive(frame.lease) || !frame.capture.open()) { return null; }
            return frame.engineEvidence(context, close);
        } catch (RuntimeException failure) {
            frame.continuationFailed(failure); frame.omitEvidence(); return null;
        } catch (Error failure) { ledger.evidenceIncomplete(); throw failure; }
        finally { frame.observingEngine = false; if (close && current(frame)) { discard(frame); } }
    }

    void evidencePublicationReturned() { ledger.evidenceReturned(); }

    private Frame prepare(boolean bottom, MulliganDecisionRequest request, Lease lease, AiObservationAccounting.Scope scope,
            java.util.function.Function<Lease, AiMulliganCapture> factory) {
        final Frame previous;
        synchronized (lifetime) {
            if (retired || !lease.open() || preparing != null || pending != null
                    && (!pending.capture.callbackClosed() || pending.observingEngine || pending.publishing)) { return null; }
            previous = pending; pending = null; preparing = lease;
        }
        if (previous != null) { previous.capture.retire(); }
        AiMulliganCapture capture = null;
        boolean bound = false;
        try {
            capture = factory.apply(lease);
            if (capture == null) { return null; }
            final Frame frame = new Frame(capture, bottom, request.origin().name(), lease, scope);
            synchronized (lifetime) {
                if (retired || preparing != lease || !lease.open()) { return null; }
                pending = frame; preparing = null; bound = true;
            }
            return frame;
        } finally {
            synchronized (lifetime) { if (preparing == lease) { preparing = null; } }
            if (!bound && capture != null) { capture.retire(); }
        }
    }

    private void discard(Frame frame) {
        synchronized (lifetime) { if (pending == frame) { pending = null; } }
        frame.capture.retire();
    }

    private void failed(Game original, Lease lease, AiObservationAccounting.Scope scope, RuntimeException failure) {
        if (alive(lease) || lease == null && !retired && original.isRecordingAiDecisions()) {
            scope.failure(); original.recordEventObservationFailure(failure);
        } else { scope.admissionClosed(); }
    }

    private <T> T observe(boolean bottom, MulliganDecisionRequest request, BooleanSupplier supports,
            java.util.function.Function<Lease, AiMulliganCapture> factory, Supplier<T> nativeCall) {
        final Game original = game; final PlayerControllerAi originalOwner = owner;
        if (retired || original == null || originalOwner == null || !original.isRecordingAiDecisions()) { return nativeCall.get(); }
        final var scope = ledger.enter();
        if (scope == null) { return nativeCall.get(); }
        Frame frame = null; Lease lease = null; boolean nativeStarted = false; boolean planning = false;
        try {
            scope.classify(bottom ? "MULLIGAN_BOTTOM_BATCH" : "MULLIGAN_KEEP_HAND");
            try {
                lease = new Lease(original.getObservationPermission(), originalOwner.getPlayer().getObservationControlPermission());
                if (!alive(lease)) { scope.admissionClosed(); }
                else if (AiPlanningSuppression.active() || !supports.getAsBoolean()) { scope.unsupported(); }
                else {
                    frame = prepare(bottom, request, lease, scope, factory);
                    if (frame == null) { if (!alive(lease)) { scope.admissionClosed(); } else { scope.unsupported(); } }
                    else { planning = true; scope.prepared(); frame.start(original, scope); }
                }
            } catch (RuntimeException failure) {
                failed(original, lease, scope, failure);
                if (frame != null) { discard(frame); frame = null; }
            } catch (Error failure) {
                scope.failure(); throw failure;
            }
            scope.callbackStarted(); nativeStarted = true;
            if (frame != null) { frame.nativeActive = frame.startReturned && current(frame) && alive(frame.lease); }
            // Native scoring remains one question even if publication fails or retirement occurs.
            final boolean previousPlanning = planning && AiPlanningSuppression.enter(true);
            final long started = System.nanoTime();
            long elapsed = 0L;
            final T result;
            try {
                try { result = nativeCall.get(); }
                finally {
                    elapsed = Math.max(0L, System.nanoTime() - started);
                    if (frame != null) { frame.nativeActive = false; frame.methodOpen = false; }
                    if (planning) { AiPlanningSuppression.restore(previousPlanning); }
                }
            }
            catch (RuntimeException | Error nativeFailure) {
                scope.callbackThrew();
                if (frame != null) {
                    try { frame.finish(original, "ERROR", null, elapsed, scope); }
                    catch (RuntimeException | Error secondary) { if (secondary != nativeFailure) { nativeFailure.addSuppressed(secondary); } }
                }
                throw nativeFailure;
            }
            scope.callbackReturned();
            if (frame != null) { frame.finish(original, "COMPLETED", result, elapsed, scope); }
            return result;
        } finally {
            if (!nativeStarted && frame != null) { discard(frame); }
            scope.exit();
        }
    }

    private final class Frame {
        final AiMulliganCapture capture;
        final boolean bottom;
        final String origin;
        final Lease lease;
        final AiObservationAccounting.Scope scope;
        final NativeCall nativeCall = new NativeCall();
        final long nativeThread = Thread.currentThread().getId();
        final String id = AiChoiceRecorder.nextChoiceId();
        boolean nativeActive;
        boolean nativeClaimed;
        boolean methodOpen;
        boolean publishing;
        boolean observingEngine;
        boolean stageDisabled;
        int evidenceOrdinal;
        long omittedEvidence;
        Path policyPath;
        boolean nativeError;
        Boolean nativeKeep;
        boolean nullBatch;
        volatile boolean startReturned;
        volatile boolean terminalReturned;
        Frame(AiMulliganCapture capture, boolean bottom, String origin, Lease lease, AiObservationAccounting.Scope scope) {
            this.capture = capture; this.bottom = bottom; this.origin = origin; this.lease = lease; this.scope = scope;
        }
        NativeCall claimNative(boolean requestedBottom) {
            if (nativeThread != Thread.currentThread().getId() || bottom != requestedBottom || !nativeActive
                    || nativeClaimed || publishing || !current(this) || !alive(lease)) { return null; }
            // A failed first metadata check must not let a later nested method repair/steal the claim.
            nativeClaimed = true;
            if (!capture.open()) { return null; }
            methodOpen = true; return nativeCall;
        }
        boolean nativeOpen(NativeCall call) {
            return nativeThread == Thread.currentThread().getId() && call == nativeCall && nativeActive && methodOpen
                    && !publishing && current(this) && alive(lease) && capture.open();
        }
        void metadataFailed(RuntimeException failure) {
            final Game original = game;
            if (original != null && current(this)) { failed(original, lease, scope, failure); }
        }
        void omitEvidence() { if (omittedEvidence != Long.MAX_VALUE) { omittedEvidence++; } }
        void continuationFailed(RuntimeException failure) {
            final Game original = game;
            if (original != null && current(this) && alive(lease)) { ledger.evidenceIncomplete(); original.recordEventObservationFailure(failure); }
        }
        boolean accepts(MulliganObservationContext context) {
            if (context instanceof MulliganObservationContext.Close c) {
                return c.outcome() == MulliganObservationContext.CloseOutcome.ERROR
                        || c.outcome() == MulliganObservationContext.CloseOutcome.CANCELLED && !nativeError;
            }
            if (nativeError) { return false; }
            if (context instanceof MulliganObservationContext.KeepApplied) { return !bottom && Boolean.TRUE.equals(nativeKeep); }
            if (context instanceof MulliganObservationContext.MulliganSelected) { return !bottom && Boolean.FALSE.equals(nativeKeep); }
            return bottom && !nullBatch && (context instanceof MulliganObservationContext.MoveReturned || context instanceof MulliganObservationContext.BatchIterated);
        }
        AiChoiceEvent engineEvidence(MulliganObservationContext context, boolean close) {
            final Map<String, Object> body;
            final String tag;
            if (!close) {
                if (evidenceOrdinal >= 16 || !capture.continuationEvidencePermit()) { omitEvidence(); return null; }
                final var move = (MulliganObservationContext.MoveReturned) context;
                final var requested = capture.continuationCard(move.requestedCard());
                final var returned = capture.continuationCard(move.returnedCard());
                if ("CAPTURE_FAILED".equals(requested.get("reason")) || "CAPTURE_FAILED".equals(returned.get("reason"))) { ledger.evidenceIncomplete(); }
                body = Map.of("requested", requested, "returned", returned); tag = "MOVE_ROUTINE_RETURNED";
            } else {
                final String outcome = context instanceof MulliganObservationContext.KeepApplied ? "KEEP_APPLIED"
                        : context instanceof MulliganObservationContext.MulliganSelected ? "MULLIGAN_SELECTED"
                        : context instanceof MulliganObservationContext.BatchIterated ? "BATCH_ITERATED"
                        : ((MulliganObservationContext.Close) context).outcome().name();
                body = Map.of("outcome", outcome, "omittedEvidence", omittedEvidence); tag = "ENGINE_CLOSE";
            }
            final var value = record("EVIDENCE"); value.put("ordinal", evidenceOrdinal + 1); value.put("tag", tag); value.put("body", body);
            final var event = new AiChoiceEvent(value);
            if (!current(this) || !alive(lease) || !capture.open()) { return null; }
            evidenceOrdinal++; ledger.evidenceAttempt(); return event;
        }
        void policy(NativeCall call, Path path) {
            if (!nativeOpen(call)) { return; }
            if (policyPath != null && !(policyPath == Path.SMART && path == Path.SMART_FALLBACK)) {
                throw new IllegalStateException("Contradictory native mulligan policy stages");
            }
            policyPath = path;
            if (stageDisabled || evidenceOrdinal >= 16 || !capture.policyEvidencePermit()) { omitEvidence(); return; }
            final var value = record("EVIDENCE");
            value.put("ordinal", evidenceOrdinal + 1); value.put("tag", "POLICY_STAGE"); value.put("body", Map.of("path", path.name()));
            final var event = new AiChoiceEvent(value);
            if (!nativeOpen(call)) { return; }
            final Game original = game;
            if (original == null) { return; }
            publishing = true;
            try {
                evidenceOrdinal++; ledger.evidenceAttempt(); original.fireEvent(event); ledger.evidenceReturned();
            } catch (RuntimeException failure) {
                metadataFailed(failure);
                // Delivery may be uncertain; do not publish an ordinal gap or later successful association.
                discard(this);
            } finally { publishing = false; }
        }
        private Map<String, Object> record(String status) {
            final Map<String, Object> result = new LinkedHashMap<>();
            result.put("choiceSchemaVersion", 2); result.put("choiceId", id); result.put("status", status); return result;
        }
        void start(Game original, AiObservationAccounting.Scope scope) {
            final var value = record("STARTED");
            value.put("choiceType", bottom ? "BOTTOM_BATCH" : "KEEP_HAND");
            value.put("boundary", bottom ? "MULLIGAN_BOTTOM_BATCH" : "MULLIGAN_KEEP_HAND");
            value.put("origin", origin); value.put("chooserPlayerId", capture.chooserId()); value.put("chooserKind", "AI");
            value.put("subjectPlayerId", capture.chooserId()); value.put("parentChoiceId", null);
            value.put("procedure", capture.procedure()); value.put("admission", capture.admission());
            final var entry = capture.entry(); final var hand = capture.hand();
            value.put("entry", entry);
            value.put("request", Map.of("cardsToReturn", capture.cardsToReturn(), "countMeaning", bottom ? "REQUESTED_BOTTOM_BATCH"
                    : capture.procedure().get("rule").equals("London") ? "RULE_TUCK_TOTAL" : "UNUSED_RULE_COUNT", "hand", hand));
            if (entry.get("coverage").equals("UNAVAILABLE") || hand.get("coverage").equals("UNAVAILABLE")) { scope.unavailable(); }
            if ("CAPTURE_FAILED".equals(entry.get("reason")) || "CAPTURE_FAILED".equals(hand.get("reason"))) { scope.failure(); }
            final var event = new AiChoiceEvent(value);
            if (!current(this) || !alive(lease) || !capture.open()) { return; }
            scope.startAttempt(); original.fireEvent(event); scope.startReturned(); startReturned = true;
        }
        void finish(Game original, String status, Object result, long elapsed, AiObservationAccounting.Scope scope) {
            try {
                nativeError = status.equals("ERROR"); nativeKeep = !bottom && !nativeError ? (Boolean) result : null; nullBatch = bottom && result == null;
                if (!startReturned || !current(this) || !alive(lease) || !capture.open()) { return; }
                final Map<String, Object> observed = status.equals("ERROR") ? null : bottom ? capture.batchResult((CardCollectionView) result)
                        : Map.of("kind", "KEEP_RESULT", "keep", (Boolean) result);
                final var value = record(status); value.put("result", observed); value.put("policyPath", policyPath == null ? "UNKNOWN" : policyPath.name()); value.put("elapsedNanos", elapsed);
                if (observed != null && bottom && observed.get("items") instanceof Map<?, ?> projection
                        && "CAPTURE_FAILED".equals(projection.get("reason"))) { scope.failure(); }
                final var event = new AiChoiceEvent(value);
                if (!current(this) || !alive(lease) || !capture.open()) { return; }
                scope.terminalAttempt(); original.fireEvent(event); scope.terminalReturned(); terminalReturned = true;
            } catch (RuntimeException failure) { failed(original, lease, scope, failure); }
            catch (Error failure) { scope.failure(); throw failure; }
            finally { capture.finishCallback(); }
        }
    }
}
