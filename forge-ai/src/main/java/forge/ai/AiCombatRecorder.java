package forge.ai;

import forge.game.Game;
import forge.game.combat.Combat;
import forge.game.combat.CombatDeclarationRequest;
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
    private final long chooserId;
    private boolean startReturned;

    AiCombatRecorder(final Game game, final AiCombatCapture capture, final CombatDeclarationRequest request) {
        this.game = game;
        this.capture = capture;
        attack = request.origin() == CombatDeclarationRequest.Origin.PHASE_ATTACK_DECLARATION;
        chooserId = request.chooser().getId();
    }

    boolean nativeFinished() { return capture.nativeFinished(); }
    void retire() { capture.retire(); game = null; }
    private boolean open() { return game != null && capture.open(); }

    static <T> T observeDeclaration(final PlayerControllerAi owner, final Player subject, final Combat combat,
            final CombatDeclarationRequest request, final CombatDeclarationRequest.Origin origin, final Supplier<T> callback) {
        final Game game = owner.getPlayer().getGame();
        if (!owner.combatCaptureConfigured() || !game.isRecordingAiDecisions()) { return callback.get(); }
        final AiObservationAccounting ledger = owner.observationAccounting();
        final AiObservationAccounting.Scope accounting = ledger == null ? null : ledger.enter();
        AiCombatRecorder recorder = null;
        try {
            if (accounting != null) { accounting.classify(origin == CombatDeclarationRequest.Origin.PHASE_ATTACK_DECLARATION
                    ? "COMBAT_ATTACK_DECLARATION" : "COMBAT_BLOCK_DECLARATION"); }
            try {
                if (request != null && request.origin() == origin) { recorder = owner.prepareCombatDeclaration(subject, combat, request); }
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
                result = recorder == null ? callback.get() : AiChoiceRecorder.planning(owner.getPlayer(), callback);
            } catch (RuntimeException | Error nativeFailure) {
                if (accounting != null) { accounting.callbackThrew(); }
                if (recorder != null) {
                    // An observation failure must not replace the original native exception object.
                    try { recorder.finish("ERROR", accounting); }
                    catch (RuntimeException | Error observationFailure) {
                        if (observationFailure != nativeFailure) { nativeFailure.addSuppressed(observationFailure); }
                    }
                }
                throw nativeFailure;
            }
            if (accounting != null) { accounting.callbackReturned(); }
            if (recorder != null) { recorder.finish("COMPLETED", accounting); }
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
        record.put("choiceType", attack ? "ATTACK_DECLARATION" : "BLOCK_DECLARATION");
        record.put("boundary", attack ? "COMBAT_ATTACK_DECLARATION" : "COMBAT_BLOCK_DECLARATION");
        record.put("chooserPlayerId", chooserId); record.put("chooserKind", "AI");
        record.put("subject", Map.of("type", "PLAYER", "id", chooserId));
        record.put("origin", attack ? "PHASE_ATTACK_DECLARATION" : "PHASE_BLOCK_DECLARATION");
        record.put("parentChoiceId", null);
        final var entry = capture.entry(); final var request = capture.declarationRequest();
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

    private void finish(final String status, final AiObservationAccounting.Scope accounting) {
        try {
            if (!startReturned || !open()) { return; }
            final Map<String, Object> record = record(status);
            final Map<String, Object> result = status.equals("ERROR") ? null : capture.declarationResult();
            record.put("result", result); record.put("elapsedNanos", Math.max(0L, System.nanoTime() - started));
            if (accounting != null && result != null && "CAPTURE_FAILED".equals(result.get("reason"))) { accounting.failure(); }
            final AiChoiceEvent event = new AiChoiceEvent(record);
            final Game current = game;
            if (current == null || !open()) { return; }
            if (accounting != null) { accounting.terminalAttempt(); }
            current.fireEvent(event);
            if (accounting != null) { accounting.terminalReturned(); }
        } catch (RuntimeException failure) {
            final Game current = game;
            if (current != null) { failure(current, accounting, failure); }
        } finally { capture.finishNative(); }
    }
}
