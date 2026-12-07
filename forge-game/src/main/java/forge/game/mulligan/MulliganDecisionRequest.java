package forge.game.mulligan;

import forge.game.card.CardCollectionView;
import forge.game.player.Player;

/** Received arguments only. Synchronous metadata, never a rules command or EventBus payload. */
public record MulliganDecisionRequest(Kind kind, Origin origin, MulliganProcedure procedure,
        Player chooser, int cardsToReturn, CardCollectionView hand) {
    public enum Kind { KEEP, BOTTOM }
    public enum Origin { SERVICE_KEEP, LONDON_REDRAW_BOTTOM, HOUSTON_KEEP_BOTTOM }
}
