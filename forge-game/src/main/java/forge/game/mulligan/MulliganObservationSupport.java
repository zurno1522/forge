package forge.game.mulligan;

import forge.game.Game;
import forge.game.event.MulliganObservationContext;

import java.util.function.Function;

/** Synchronous borrowed engine facts; no AI dependency, rules event, retained provider or native replay. */
final class MulliganObservationSupport {
    private MulliganObservationSupport() { }

    static void forced(Game game, MulliganProcedure procedure) {
        if (procedure == null) { return; }
        try {
            if (game.isRecordingAiDecisions()) { game.observeEngine(new MulliganObservationContext.ForcedKeep(procedure)); }
        } catch (RuntimeException failure) { game.recordEventObservationFailure(failure); }
    }

    static void emit(Game game, MulliganDecisionRequest request,
            Function<MulliganDecisionRequest, MulliganObservationContext> context) {
        if (request == null) { return; }
        try {
            if (game.isRecordingAiDecisions()) { game.observeEngine(context.apply(request)); }
        } catch (RuntimeException failure) { game.recordEventObservationFailure(failure); }
    }

    static void failed(Game game, MulliganDecisionRequest request, Throwable primary) {
        try { emit(game, request, r -> new MulliganObservationContext.Close(r, MulliganObservationContext.CloseOutcome.ERROR)); }
        catch (RuntimeException | Error secondary) { if (secondary != primary) { primary.addSuppressed(secondary); } }
    }
}
