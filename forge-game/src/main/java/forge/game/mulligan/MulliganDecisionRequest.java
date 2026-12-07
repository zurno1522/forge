package forge.game.mulligan;

import forge.game.card.CardCollectionView;
import forge.game.player.Player;

/** Received arguments only. Synchronous metadata, never a rules command or EventBus payload. */
public final class MulliganDecisionRequest {
    public enum Kind { KEEP, BOTTOM }
    public enum Origin { SERVICE_KEEP, LONDON_REDRAW_BOTTOM, HOUSTON_KEEP_BOTTOM }

    /** Root-free exact-question identity; retaining this cannot retain the request, hand or game. */
    public static final class Identity { private Identity() { } }

    private final Identity identity = new Identity();
    private final Kind kind;
    private final Origin origin;
    private final MulliganProcedure procedure;
    private final Player chooser;
    private final int cardsToReturn;
    private final CardCollectionView hand;

    /** Pure field transport. No validation, getters, traversal, copying or global registration. */
    public MulliganDecisionRequest(Kind kind, Origin origin, MulliganProcedure procedure,
            Player chooser, int cardsToReturn, CardCollectionView hand) {
        this.kind = kind; this.origin = origin; this.procedure = procedure;
        this.chooser = chooser; this.cardsToReturn = cardsToReturn; this.hand = hand;
    }

    public Identity identity() { return identity; }
    public Kind kind() { return kind; }
    public Origin origin() { return origin; }
    public MulliganProcedure procedure() { return procedure; }
    public Player chooser() { return chooser; }
    public int cardsToReturn() { return cardsToReturn; }
    public CardCollectionView hand() { return hand; }
}
