package forge.game.phase;

import forge.game.Game;
import forge.game.player.Player;

/** Borrowed synchronous priority ingress, never an EventBus payload or asynchronous authority. */
public record PriorityDecisionRequest(Origin origin, Game game, PhaseHandler phaseHandler,
        Player chooser, Player turnPlayer, PhaseType phase) {
    public enum Origin { ENGINE_PRIORITY }
}
