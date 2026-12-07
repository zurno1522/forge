package forge.game.event;

import forge.game.card.Card;
import forge.game.mulligan.MulliganDecisionRequest;
import forge.game.mulligan.MulliganProcedure;

/** Borrowed synchronous continuation facts; never retained or posted to the rules/UI bus. */
public sealed interface MulliganObservationContext extends EngineObservationContext {
    record ForcedKeep(MulliganProcedure procedure) implements MulliganObservationContext { }
    record KeepApplied(MulliganDecisionRequest request) implements MulliganObservationContext { }
    record MulliganSelected(MulliganDecisionRequest request) implements MulliganObservationContext { }
    record MoveReturned(MulliganDecisionRequest request, Card requestedCard, Card returnedCard) implements MulliganObservationContext { }
    record BatchIterated(MulliganDecisionRequest request) implements MulliganObservationContext { }
    record Close(MulliganDecisionRequest request, CloseOutcome outcome) implements MulliganObservationContext { }
    enum CloseOutcome { CANCELLED, ERROR }
}
