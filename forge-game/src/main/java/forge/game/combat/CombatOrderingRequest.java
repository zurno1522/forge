package forge.game.combat;

import forge.game.card.Card;
import forge.game.card.CardCollection;
import forge.game.player.Player;

/** Retains the actual received sequence; it deliberately does not snapshot or validate it. */
public record CombatOrderingRequest(Origin origin, Player chooser, Card subject, Combat combat,
        CardCollection receivedOrder, Card newBlocker) implements CombatRequest {
    public enum Origin { PHASE_BLOCKER_ORDER, PHASE_ATTACKER_ORDER, PHASE_BLOCKER_INSERTION }
}
