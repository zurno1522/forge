package forge.game.event;

import forge.game.card.Card;
import forge.game.combat.Combat;
import forge.game.combat.CombatDeclarationRequest;
import forge.game.combat.CombatRequest;

/** Borrowed synchronous engine facts, never EventBus payloads or commands. */
public sealed interface CombatObservationContext extends EngineObservationContext {
    CombatRequest request();
    record Cost(CombatDeclarationRequest request, Card card, boolean accepted) implements CombatObservationContext { }
    record Repair(CombatDeclarationRequest request, Combat combat) implements CombatObservationContext { }
    record Commit(CombatDeclarationRequest request, Combat combat) implements CombatObservationContext { }
    record Application(CombatRequest request, ApplicationOutcome outcome) implements CombatObservationContext { }
    record Close(CombatRequest request, CloseOutcome outcome) implements CombatObservationContext { }

    enum ApplicationOutcome { ORDER_APPLIED, DAMAGE_MAP_APPLIED, DAMAGE_DEFERRED }
    enum CloseOutcome { COMMITTED, APPLIED, DEFERRED, RETRY, CANCELLED, ERROR }
}
