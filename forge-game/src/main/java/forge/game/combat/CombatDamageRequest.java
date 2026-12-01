package forge.game.combat;

import forge.game.GameEntity;
import forge.game.card.Card;
import forge.game.card.CardCollectionView;
import forge.game.player.Player;

/** Native allocation arguments, including nullable remaining/defender; no getters or copies at construction. */
public record CombatDamageRequest(Origin origin, Player chooser, Card subject, Combat combat,
        CardCollectionView opposition, CardCollectionView remaining, int damage,
        GameEntity defender, boolean overrideOrder, Step step) implements CombatRequest {
    public enum Origin { PHASE_ATTACKER_DAMAGE, PHASE_BLOCKER_DAMAGE }
    public enum Step { FIRST_STRIKE, NORMAL }
}
