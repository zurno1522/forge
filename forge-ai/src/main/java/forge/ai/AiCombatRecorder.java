package forge.ai;

import forge.game.Game;
import forge.game.combat.Combat;
import forge.game.combat.CombatDeclarationRequest;
import forge.game.combat.CombatRequest;
import forge.game.combat.CombatOrderingRequest;
import forge.game.combat.CombatDamageRequest;
import forge.game.player.Player;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Supplier;

/** Original-controller source-free native lifetime; engine continuation has a separate later lifetime. */
final class AiCombatRecorder {
    private volatile Game game;
    private final AiCombatCapture capture;
    private final String id = AiChoiceRecorder.nextChoiceId();
    private final long started = System.nanoTime();
    private final boolean attack;
    private final boolean declaration;
    private final long chooserId;
    private final String choiceType;
    private final String origin;
    private final Map<String, Object> subject;
    private boolean startReturned;
    private boolean terminalReturned;
    private String nativeStatus;
    private String nativeResultKind;
    private String applicationOutcome;
    private int evidenceCount;
    private long omittedEvidence;
    private boolean engineClosed;
    private final long nativeThread = Thread.currentThread().getId();
    private volatile boolean nativeActive;
    private AiCombatWorkers activeWorkers;
    private final AiObservationAccounting sourceAccounting;

    enum Point {
        HEURISTIC_RETURNED, BANDING_RETURNED, SEARCH_REPLACED, SEARCH_NOT_REPLACED,
        OUTER_EXPIRED, FEASIBILITY_FILTERED, REQUIRED_BLOCKS_COMPLETED,
        NATIVE_LEGALITY_REPAIRED, TEAM_BLOCKS_ROLLED_BACK
    }

    AiCombatRecorder(final Game game, final AiCombatCapture capture, final CombatRequest request,
            final AiObservationAccounting sourceAccounting) {
        this.game = game;
        this.capture = capture;
        this.sourceAccounting = sourceAccounting;
        declaration = request instanceof CombatDeclarationRequest;
        if (request instanceof CombatDeclarationRequest declaration) {
            attack = declaration.origin() == CombatDeclarationRequest.Origin.PHASE_ATTACK_DECLARATION;
            choiceType = attack ? "ATTACK_DECLARATION" : "BLOCK_DECLARATION";
            origin = declaration.origin().name(); chooserId = declaration.chooser().getId();
            subject = Map.of("type", "PLAYER", "id", chooserId);
        } else if (request instanceof CombatOrderingRequest order) {
            attack = false; origin = order.origin().name(); chooserId = order.chooser().getId();
            choiceType = switch (order.origin()) {
                case PHASE_BLOCKER_ORDER -> "BLOCKER_ORDER";
                case PHASE_ATTACKER_ORDER -> "ATTACKER_ORDER";
                case PHASE_BLOCKER_INSERTION -> "BLOCKER_INSERTION";
            };
            subject = Map.of("type", "CARD", "id", order.subject().getId());
        } else {
            final CombatDamageRequest damage = (CombatDamageRequest) request;
            attack = false; choiceType = "DAMAGE_ALLOCATION"; origin = damage.origin().name();
            chooserId = damage.chooser().getId(); subject = Map.of("type", "CARD", "id", damage.subject().getId());
        }
    }

    boolean nativeFinished() { return capture.nativeFinished(); }
    void retire() {
        nativeActive = false;
        synchronized (this) { if (activeWorkers != null) { activeWorkers.close(); activeWorkers = null; } }
        capture.retire(); game = null;
    }
    private boolean open() { return game != null && capture.open(); }

    /** A nested unowned invocation suppresses stage hooks until the original callback resumes. */
    <T> T nativeScope(final boolean owned, final Supplier<T> callback) {
        if (Thread.currentThread().getId() != nativeThread) { return callback.get(); }
        final boolean previous = nativeActive;
        nativeActive = owned && !nativeFinished() && open();
        try { return callback.get(); }
        finally { nativeActive = previous && !nativeFinished() && open(); }
    }

    void nativeStage(final Player subject, final Combat combat, final CombatDeclarationRequest.Origin origin,
            final Point point, final AiObservationAccounting ledger) {
        if (Thread.currentThread().getId() != nativeThread || !nativeActive || !startReturned || nativeFinished()
                || point == null || !capture.matchesDeclaration(subject, combat, origin)) { return; }
        final boolean supported = switch (point) {
            case HEURISTIC_RETURNED, OUTER_EXPIRED -> true;
            case REQUIRED_BLOCKS_COMPLETED, TEAM_BLOCKS_ROLLED_BACK -> !attack;
            default -> attack;
        };
        if (!supported || !admitEvidence(ledger)) { return; }
        try {
            final var value = evidence("NATIVE_STAGE", Map.of("point", point.name(), "assignment", capture.assignment()));
            final Game current = game;
            if (current == null || !open()) { return; }
            if (ledger != null) { ledger.evidenceAttempt(); }
            current.fireEvent(value);
            if (ledger != null) { ledger.evidenceReturned(); }
        } catch (RuntimeException failure) {
            final Game current = game;
            if (current != null && open()) {
                if (ledger != null) { ledger.evidenceIncomplete(); }
                current.recordEventObservationFailure(failure);
            }
        }
    }

    AiCombatWorkers.Builder beginWorkers(final Player subject, final Combat combat) {
        if (Thread.currentThread().getId() != nativeThread || !nativeActive || !startReturned || nativeFinished()
                || !attack || !capture.matchesDeclaration(subject, combat, CombatDeclarationRequest.Origin.PHASE_ATTACK_DECLARATION)) { return null; }
        if (!capture.admitted()) { omitEvidence(sourceAccounting); return null; }
        if (!admitEvidence(sourceAccounting)) { return null; }
        return new AiCombatWorkers.Builder(this);
    }
    boolean reserveWorker(final AiCombatWorkers expectedSink) {
        synchronized (this) { if (activeWorkers != expectedSink) { return false; } }
        return canFreezeWorkers() && capture.reserveWorker();
    }
    String workerStopReason() { return capture.workerStopReason(); }
    synchronized boolean registerWorkers(final AiCombatWorkers sink) {
        if (!open() || activeWorkers != null) { sink.close(); return false; }
        activeWorkers = sink;
        return true;
    }
    synchronized void releaseWorkers(final AiCombatWorkers sink) { if (activeWorkers == sink) { activeWorkers = null; } }
    private boolean nativeWorkerOwner() { return Thread.currentThread().getId() == nativeThread && nativeActive && !nativeFinished() && open(); }
    boolean canFreezeWorkers() { return nativeWorkerOwner() && evidenceCount < 16; }
    void omitWorkers() { if (nativeWorkerOwner()) { omitEvidence(sourceAccounting); } }
    void workersFailed(final RuntimeException failure) {
        final Game current = game;
        if (current == null || !open()) { return; }
        omitEvidence(sourceAccounting);
        if (sourceAccounting != null) { sourceAccounting.evidenceIncomplete(); }
        current.recordEventObservationFailure(failure);
    }
    void publishWorkers(final Map<String, Object> body) {
        if (!nativeWorkerOwner() || !admitEvidence(sourceAccounting)) { return; }
        final Game current = game;
        final AiChoiceEvent event = evidence("WORKERS", body);
        if (current != null && open()) {
            final AiObservationAccounting ledger = sourceAccounting;
            if (ledger != null) { ledger.evidenceAttempt(); }
            current.fireEvent(event);
            if (ledger != null) { ledger.evidenceReturned(); }
        }
    }
    boolean matches(final forge.game.combat.CombatRequest request) { return capture.matches(request); }

    /** Detached before collector locking. No event emission or publication callback here. */
    AiChoiceEvent engineEvidence(final forge.game.event.CombatObservationContext fact,
            final forge.game.event.Event event, final AiObservationAccounting ledger) {
        if (!matches(fact.request()) || !capture.nativeFinished() || !terminalReturned || engineClosed) { return null; }
        final String tag;
        final Map<String, Object> body;
        if (fact instanceof forge.game.event.CombatObservationContext.Close close) {
            if (!observedClose(fact, event)) { return null; }
            tag = "ENGINE_CLOSE";
            body = Map.of("outcome", close.outcome().name(), "omittedEvidence", omittedEvidence);
            engineClosed = true;
        } else {
            if ("ERROR".equals(nativeStatus)) { return null; }
            if (fact instanceof forge.game.event.CombatObservationContext.Application application) {
                if (event != null || application.outcome() == null || applicationOutcome != null) { return null; }
                final String outcome = application.outcome().name();
                final boolean compatible = choiceType.equals("DAMAGE_ALLOCATION")
                        ? outcome.equals(nativeResultKind.equals("DEFER") ? "DAMAGE_DEFERRED" : "DAMAGE_MAP_APPLIED")
                        : !declaration && outcome.equals("ORDER_APPLIED");
                if (!compatible || !admitEvidence(ledger)) { return null; }
                applicationOutcome = outcome;
                tag = "ENGINE_APPLICATION"; body = Map.of("outcome", outcome);
            } else if (fact instanceof forge.game.event.CombatObservationContext.Commit commit) {
                final var request = (CombatDeclarationRequest) fact.request();
                final boolean paired = attack
                        ? event instanceof forge.game.event.GameEventAttackersDeclared attackDeclared && attackDeclared.player() == request.subject().getView()
                        : event instanceof forge.game.event.GameEventBlockersDeclared blockDeclared && blockDeclared.defendingPlayer() == request.subject().getView();
                if (!paired || commit.combat() != request.combat()) { return null; }
                if (!admitEvidence(ledger)) { return null; }
                tag = "ENGINE_COMMIT";
                body = Map.of("eventType", attack ? "ATTACKERS_DECLARED" : "BLOCKERS_DECLARED", "assignment", capture.assignment());
            } else if (fact instanceof forge.game.event.CombatObservationContext.Repair repair) {
                if (event != null || repair.combat() != ((CombatDeclarationRequest) fact.request()).combat()) { return null; }
                if (!admitEvidence(ledger)) { return null; }
                tag = "ENGINE_REPAIR"; body = Map.of("assignment", capture.assignment());
            } else if (fact instanceof forge.game.event.CombatObservationContext.Cost cost) {
                if (event != null) { return null; }
                if (!admitEvidence(ledger)) { return null; }
                final var entity = capture.entity(cost.card());
                if (!"COMPLETE".equals(entity.get("coverage"))) { omitEvidence(ledger); return null; }
                tag = "ENGINE_COST";
                body = Map.of("entity", entity.get("value"), "outcome", cost.accepted() ? "ACCEPTED" : "DECLINED");
            } else { return null; }
        }
        final AiChoiceEvent value = evidence(tag, body);
        if (!open()) { return null; }
        if (ledger != null) { ledger.evidenceAttempt(); }
        return value;
    }

    boolean observedClose(final forge.game.event.CombatObservationContext fact, final forge.game.event.Event event) {
        if (event != null || !(fact instanceof forge.game.event.CombatObservationContext.Close close)
                || close.outcome() == null) { return false; }
        final var outcome = close.outcome();
        if ("ERROR".equals(nativeStatus)) { return outcome == forge.game.event.CombatObservationContext.CloseOutcome.ERROR; }
        if (outcome == forge.game.event.CombatObservationContext.CloseOutcome.RETRY
                || outcome == forge.game.event.CombatObservationContext.CloseOutcome.CANCELLED
                || outcome == forge.game.event.CombatObservationContext.CloseOutcome.ERROR) { return true; }
        if (declaration) { return outcome == forge.game.event.CombatObservationContext.CloseOutcome.COMMITTED; }
        if (choiceType.equals("DAMAGE_ALLOCATION")) {
            // A lost start/terminal must still release the borrowed request on an actual compatible close.
            if (nativeResultKind == null) {
                return outcome == forge.game.event.CombatObservationContext.CloseOutcome.DEFERRED
                        || outcome == forge.game.event.CombatObservationContext.CloseOutcome.APPLIED;
            }
            return outcome == ("DEFER".equals(nativeResultKind)
                    ? forge.game.event.CombatObservationContext.CloseOutcome.DEFERRED
                    : forge.game.event.CombatObservationContext.CloseOutcome.APPLIED);
        }
        return outcome == forge.game.event.CombatObservationContext.CloseOutcome.APPLIED;
    }

    private boolean admitEvidence(final AiObservationAccounting ledger) {
        if (evidenceCount < 16) { return true; }
        omitEvidence(ledger); return false;
    }

    private void omitEvidence(final AiObservationAccounting ledger) {
        if (omittedEvidence == Long.MAX_VALUE) {
            if (ledger != null) { ledger.incomplete(); }
        } else { omittedEvidence++; }
    }

    private AiChoiceEvent evidence(final String tag, final Map<String, Object> body) {
        final var record = record("EVIDENCE");
        record.put("ordinal", ++evidenceCount); record.put("tag", tag); record.put("body", body);
        return new AiChoiceEvent(record);
    }

    static <T> T observeDeclaration(final PlayerControllerAi owner, final Player subject, final Combat combat,
            final CombatDeclarationRequest request, final CombatDeclarationRequest.Origin origin, final Supplier<T> callback) {
        final String family = origin == CombatDeclarationRequest.Origin.PHASE_ATTACK_DECLARATION ? "ATTACK_DECLARATION" : "BLOCK_DECLARATION";
        return observe(owner, family, () -> request != null && request.origin() == origin
                ? owner.prepareCombatDeclaration(subject, combat, request) : null, callback);
    }

    static <T> T observeQuestion(final PlayerControllerAi owner, final CombatRequest request,
            final String family, final boolean receivedMatches, final Supplier<T> callback) {
        return observe(owner, family, () -> receivedMatches ? owner.prepareCombatQuestion(request) : null, callback);
    }

    private static <T> T observe(final PlayerControllerAi owner, final String family,
            final Supplier<AiCombatRecorder> prepare, final Supplier<T> callback) {
        final Game game = owner.getPlayer().getGame();
        if (!owner.combatCaptureConfigured() || !game.isRecordingAiDecisions()) { return callback.get(); }
        final AiObservationAccounting ledger = owner.observationAccounting();
        final AiObservationAccounting.Scope accounting = ledger == null ? null : ledger.enter();
        AiCombatRecorder recorder = null;
        try {
            if (accounting != null) { accounting.classify("COMBAT_" + family); }
            try {
                recorder = prepare.get();
                if (recorder == null) {
                    if (accounting != null) {
                        if (!game.isRecordingAiDecisions() || Thread.currentThread().isInterrupted()) { accounting.admissionClosed(); }
                        else { accounting.unsupported(); }
                    }
                } else { recorder.start(accounting); }
            } catch (RuntimeException failure) { failure(game, accounting, failure); }
            if (accounting != null) { accounting.callbackStarted(); }
            final T result;
            try {
                final AiCombatRecorder actual = recorder;
                result = recorder == null ? owner.runCombatNative(null, callback)
                        : AiChoiceRecorder.planning(owner.getPlayer(), () -> owner.runCombatNative(actual, callback));
            } catch (RuntimeException | Error nativeFailure) {
                if (accounting != null) { accounting.callbackThrew(); }
                if (recorder != null) {
                    // An observation failure must not replace the original native exception object.
                    try { recorder.finish("ERROR", null, accounting); }
                    catch (RuntimeException | Error observationFailure) {
                        if (observationFailure != nativeFailure) { nativeFailure.addSuppressed(observationFailure); }
                    }
                }
                throw nativeFailure;
            }
            if (accounting != null) { accounting.callbackReturned(); }
            if (recorder != null) { recorder.finish("COMPLETED", result, accounting); }
            return result;
        } finally { if (accounting != null) { accounting.exit(); } }
    }

    private static void failure(final Game game, final AiObservationAccounting.Scope accounting, final RuntimeException failure) {
        if (game.isRecordingAiDecisions()) {
            if (accounting != null) { accounting.failure(); }
            game.recordEventObservationFailure(failure);
        }
    }

    private Map<String, Object> record(final String status) {
        final Map<String, Object> value = new LinkedHashMap<>();
        value.put("choiceSchemaVersion", 2); value.put("choiceId", id); value.put("status", status);
        return value;
    }

    private void start(final AiObservationAccounting.Scope accounting) {
        if (accounting != null) { accounting.prepared(); }
        final Map<String, Object> record = record("STARTED");
        record.put("choiceType", choiceType);
        record.put("boundary", "COMBAT_" + choiceType);
        record.put("chooserPlayerId", chooserId); record.put("chooserKind", "AI");
        record.put("subject", subject);
        record.put("origin", origin);
        record.put("parentChoiceId", null);
        final var entry = capture.entry(); final var request = capture.requestProjection();
        record.put("entry", entry); record.put("admission", capture.admission()); record.put("request", request);
        if (accounting != null && ("UNAVAILABLE".equals(entry.get("coverage")) || "UNAVAILABLE".equals(request.get("coverage")))) { accounting.unavailable(); }
        if (accounting != null && ("CAPTURE_FAILED".equals(entry.get("reason")) || "CAPTURE_FAILED".equals(request.get("reason")))) { accounting.failure(); }
        final AiChoiceEvent event = new AiChoiceEvent(record);
        final Game current = game;
        if (current == null || !open()) { return; }
        if (accounting != null) { accounting.startAttempt(); }
        current.fireEvent(event);
        startReturned = true;
        if (accounting != null) { accounting.startReturned(); }
    }

    private void finish(final String status, final Object nativeResult, final AiObservationAccounting.Scope accounting) {
        try {
            if (!startReturned || !open()) { return; }
            nativeResultKind = status.equals("ERROR") ? null : declaration ? "ASSIGNMENT"
                    : choiceType.equals("DAMAGE_ALLOCATION") ? nativeResult == null ? "DEFER" : "MAP"
                    : nativeResult == null ? "NULL" : "SEQUENCE";
            final Map<String, Object> record = record(status);
            final Map<String, Object> result = status.equals("ERROR") ? null : capture.resultProjection(nativeResult);
            record.put("result", result); record.put("elapsedNanos", Math.max(0L, System.nanoTime() - started));
            if (accounting != null && result != null && "CAPTURE_FAILED".equals(result.get("reason"))) { accounting.failure(); }
            final AiChoiceEvent event = new AiChoiceEvent(record);
            final Game current = game;
            if (current == null || !open()) { return; }
            if (accounting != null) { accounting.terminalAttempt(); }
            current.fireEvent(event);
            terminalReturned = true;
            nativeStatus = status;
            if (accounting != null) { accounting.terminalReturned(); }
        } catch (RuntimeException failure) {
            final Game current = game;
            if (current != null) { failure(current, accounting, failure); }
        } finally { capture.finishNative(); }
    }
}
