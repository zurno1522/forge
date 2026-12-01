package forge.game.combat;

import forge.game.player.Player;

/** Received engine arguments only; construction performs no validation or observation. */
public record CombatDeclarationRequest(Origin origin, Player chooser, Player subject, Combat combat) implements CombatRequest {
    public enum Origin { PHASE_ATTACK_DECLARATION, PHASE_BLOCK_DECLARATION }
}
